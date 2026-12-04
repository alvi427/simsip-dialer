package com.simsip.dialer

import android.app.ActivityManager
import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.telecom.Connection
import android.telecom.DisconnectCause
import org.linphone.core.Account
import org.linphone.core.AudioDevice
import org.linphone.core.Call
import org.linphone.core.Core
import org.linphone.core.CoreListenerStub
import org.linphone.core.Factory
import org.linphone.core.Reason
import org.linphone.core.RegistrationState
import org.linphone.core.TransportType
import java.io.File

/**
 * SIP কল শুরুর সময় Core তৈরি হয়, কল শেষে Core পুরোপুরি বন্ধ হয়।
 * কোনো স্থায়ী রেজিস্ট্রেশন বা ব্যাকগ্রাউন্ড কানেকশন থাকে না।
 */
object SipManager {
    private val main = Handler(Looper.getMainLooper())
    private var core: Core? = null
    private var appCtx: Context? = null
    private var pendingNumber: String? = null
    private var server = ""
    private var fallback: Runnable? = null
    private var recFile: File? = null
    private var recording = false
    private var startedAt = 0L
    private var logged = true

    var isActive = false
        private set
    var lastStatus = ""
        private set
    var currentNumber = ""
        private set
    var connectedAt = 0L
        private set
    var onStatus: ((String) -> Unit)? = null
    var telecomConn: SipConnection? = null

    // ---- ডায়াগনস্টিক: মাইকে আসলেই আওয়াজ ঢুকছে কিনা মাপে ----
    private var micMax = -200f
    private val micSeen = HashSet<Int>()
    private val micSampler: Runnable = object : Runnable {
        override fun run() {
            try {
                val ctx = appCtx
                val c = core
                val call = theCall()
                if (ctx != null && c != null && call != null && connectedAt > 0) {
                    val v = call.recordVolume
                    if (v > micMax) micMax = v
                    micSeen.add(Math.round(v * 10))
                    val am = ctx.getSystemService(AudioManager::class.java)
                    val mi = ActivityManager.RunningAppProcessInfo()
                    ActivityManager.getMyMemoryState(mi)
                    CrashLog.note(ctx, "mic_level_dB", "max=" + "%.1f".format(java.util.Locale.US, micMax) +
                        " now=" + "%.1f".format(java.util.Locale.US, v) +
                        " distinct=" + micSeen.size)
                    CrashLog.note(
                        ctx, "audio_state",
                        "mode=${am.mode} sysMicMute=${am.isMicrophoneMute} micEnabled=${c.isMicEnabled} " +
                            "in=${c.inputAudioDevice?.type} out=${c.outputAudioDevice?.type} procImportance=${mi.importance}"
                    )
                }
            } catch (e: Throwable) {
                // ডায়াগনস্টিক ব্যর্থ হলে কল চলতে থাকবে
            }
            if (isActive) main.postDelayed(this, 1000)
        }
    }

    /** অন্য ডায়ালার থেকে কলে টেলিকম অডিও মোড বদলালে Linphone-এর মাইক-স্ট্রিম নষ্ট হতে পারে; সাউন্ড ডিভাইস রিলোড করে ঠিক করার চেষ্টা। */
    private val kick = Runnable {
        try {
            core?.reloadSoundDevices()
            appCtx?.let { CrashLog.note(it, "audio_kick", "reloadSoundDevices চালানো হয়েছে") }
        } catch (e: Throwable) {
            // ignore
        }
    }

    private fun scheduleAudioKick() {
        main.removeCallbacks(kick)
        main.postDelayed(kick, 800)
        main.postDelayed(kick, 2500)
    }

    private val stopRunnable = Runnable {
        core?.let {
            it.removeListener(listener)
            it.stop()
        }
        core = null
    }

    private val listener = object : CoreListenerStub() {
        override fun onAccountRegistrationStateChanged(
            core: Core, account: Account, state: RegistrationState?, message: String
        ) {
            when (state) {
                RegistrationState.Ok -> {
                    markLoggedIn()
                    if (pendingNumber != null) placeCall()
                }
                RegistrationState.Failed -> {
                    post("রেজিস্ট্রেশন হয়নি, সরাসরি কল চেষ্টা হচ্ছে")
                    if (pendingNumber != null) placeCall()
                }
                else -> {}
            }
        }

        override fun onCallStateChanged(core: Core, call: Call, state: Call.State?, message: String) {
            when (state) {
                Call.State.OutgoingProgress -> post("কল হচ্ছে…")
                Call.State.OutgoingRinging -> post("রিং হচ্ছে…")
                Call.State.Connected, Call.State.StreamsRunning -> {
                    markLoggedIn()
                    if (connectedAt == 0L) {
                        connectedAt = SystemClock.elapsedRealtime()
                        micMax = -200f
                        micSeen.clear()
                        main.post(micSampler)
                        if (telecomConn != null) scheduleAudioKick()
                    }
                    telecomConn?.let { if (it.state == Connection.STATE_DIALING) it.setActive() }
                    post("কথা চলছে")
                }
                Call.State.Pausing, Call.State.Paused -> post("হোল্ডে")
                Call.State.Resuming -> post("কথা চলছে")
                Call.State.Error -> {
                    post("কল ব্যর্থ: $message")
                    endTelecom(DisconnectCause.ERROR)
                    shutdown()
                }
                Call.State.End -> {
                    post("কল শেষ")
                    endTelecom(DisconnectCause.REMOTE)
                    shutdown()
                }
                Call.State.Released -> shutdown()
                Call.State.IncomingReceived -> call.decline(Reason.Busy)
                else -> {}
            }
        }
    }

    private fun ensureCore(ctx: Context): Core {
        core?.let { return it }
        val factory = Factory.instance()
        factory.setDebugMode(false, "SIP")
        val c = factory.createCore(null, null, ctx)
        val t = c.transports
        t.udpPort = -1
        t.tcpPort = -1
        t.tlsPort = -1
        c.transports = t
        c.addListener(listener)
        c.start()
        core = c
        return c
    }

    private fun theCall(): Call? = core?.calls?.firstOrNull()

    fun call(
        ctx: Context, server: String, port: Int, transport: TransportType,
        user: String, pass: String, number: String
    ) {
        appCtx = ctx.applicationContext
        main.removeCallbacks(stopRunnable)
        this.server = server
        currentNumber = number
        connectedAt = 0L
        startedAt = System.currentTimeMillis()
        logged = false
        recording = false
        recFile = null
        val c = ensureCore(appCtx!!)
        val f = Factory.instance()

        c.clearAccounts()
        c.clearAllAuthInfo()
        c.addAuthInfo(f.createAuthInfo(user, null, pass, null, null, server))

        val p = c.createAccountParams()
        p.identityAddress = f.createAddress("sip:$user@$server")
        val sa = f.createAddress("sip:$server:$port")
        sa?.transport = transport
        p.serverAddress = sa
        p.isRegisterEnabled = true
        val acc = c.createAccount(p)
        c.addAccount(acc)
        c.defaultAccount = acc

        pendingNumber = number
        isActive = true
        post("সার্ভারে সংযোগ হচ্ছে…")

        fallback?.let { main.removeCallbacks(it) }
        fallback = Runnable { if (pendingNumber != null) placeCall() }
        main.postDelayed(fallback!!, 6000)
    }

    private fun placeCall() {
        fallback?.let { main.removeCallbacks(it) }
        val num = pendingNumber ?: return
        pendingNumber = null
        val c = core ?: return
        val addr = Factory.instance().createAddress("sip:$num@$server")
        if (addr == null) {
            post("নম্বর সঠিক নয়")
            shutdown()
            return
        }
        val cp = c.createCallParams(null)
        val rf = RecorderUtil.newFile(appCtx!!, "SIP", "wav")
        recFile = rf
        cp?.recordFile = rf.absolutePath
        post("কল করা হচ্ছে…")
        val call = if (cp != null) c.inviteAddressWithParams(addr, cp) else c.inviteAddress(addr)
        if (call == null) {
            post("কল শুরু করা যায়নি")
            shutdown()
        }
    }

    fun hangup() {
        val c = core
        if (c != null && c.callsNb > 0) {
            c.terminateAllCalls()
        } else {
            post("বাতিল")
            shutdown()
        }
    }

    fun isSpeaker(): Boolean = core?.outputAudioDevice?.type == AudioDevice.Type.Speaker

    fun isMuted(): Boolean = core?.isMicEnabled == false

    fun isRecording(): Boolean = recording

    fun isHeld(): Boolean {
        val s = theCall()?.state
        return s == Call.State.Paused || s == Call.State.Pausing
    }

    fun toggleSpeaker() {
        val c = core ?: return
        val wantSpeaker = !isSpeaker()
        val type = if (wantSpeaker) AudioDevice.Type.Speaker else AudioDevice.Type.Earpiece
        val target = c.audioDevices.firstOrNull { it.type == type }
        if (target != null) {
            c.outputAudioDevice = target
            appCtx?.let { if (wantSpeaker) AudioBoost.on(it) else AudioBoost.off(it) }
        }
        refreshUi()
    }

    fun toggleMute() {
        val c = core ?: return
        c.isMicEnabled = !c.isMicEnabled
        refreshUi()
    }

    fun toggleRecord() {
        val call = theCall() ?: return
        if (recording) {
            call.stopRecording()
            recording = false
        } else {
            call.startRecording()
            recording = true
        }
        refreshUi()
    }

    fun toggleHold() {
        val call = theCall() ?: return
        if (isHeld()) call.resume() else call.pause()
        refreshUi()
    }

    fun sendDtmf(ch: Char) {
        theCall()?.sendDtmf(ch)
    }

    fun setHold(h: Boolean) {
        if (h != isHeld()) toggleHold()
    }

    fun setMuted(m: Boolean) {
        appCtx?.let { CrashLog.note(it, "telecom_mute", m.toString()) }
        val c = core ?: return
        if (c.isMicEnabled == m) c.isMicEnabled = !m
    }

    fun setSpeaker(on: Boolean) {
        appCtx?.let { CrashLog.note(it, "telecom_speaker", on.toString()) }
        if (on != isSpeaker()) toggleSpeaker()
    }

    private fun endTelecom(code: Int) {
        val t = telecomConn
        telecomConn = null
        t?.finish(code)
    }

    private fun refreshUi() {
        main.post { onStatus?.invoke(lastStatus) }
        main.postDelayed({ onStatus?.invoke(lastStatus) }, 250)
    }

    private fun shutdown() {
        isActive = false
        pendingNumber = null
        recording = false
        endTelecom(DisconnectCause.LOCAL)
        main.removeCallbacks(kick)
        main.removeCallbacks(micSampler)
        fallback?.let { main.removeCallbacks(it) }
        val ctx = appCtx
        if (ctx != null) {
            SipCallService.stop(ctx)
            AudioBoost.off(ctx)
            if (!logged && currentNumber.isNotEmpty()) {
                logged = true
                val dur = if (connectedAt > 0) (SystemClock.elapsedRealtime() - connectedAt) / 1000 else 0
                SipLog.add(ctx, currentNumber, startedAt, dur)
            }
            val rf = recFile
            recFile = null
            if (rf != null) main.postDelayed({ RecorderUtil.publish(ctx, rf, "audio/x-wav") }, 1000)
        }
        main.removeCallbacks(stopRunnable)
        main.postDelayed(stopRunnable, 1500)
        main.post { onStatus?.invoke(lastStatus) }
    }

    private fun markLoggedIn() {
        appCtx?.getSharedPreferences("sip", Context.MODE_PRIVATE)
            ?.edit()?.putBoolean("ok", true)?.apply()
    }

    private fun post(s: String) {
        lastStatus = s
        main.post { onStatus?.invoke(s) }
    }
}
