package com.example.rpgsombrio.ui.combat

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import com.example.rpgsombrio.MainActivity
import com.example.rpgsombrio.R

/**
 * Mantém a mesa em rede conectada com o app em segundo plano (0.10.8).
 *
 * É um serviço em primeiro plano: o Android exige o aviso fixo "Mesa conectada" na barra de notificações enquanto ele
 * roda, e em troca trata o app como importante e não o põe para dormir tão cedo. Também segura a CPU e o Wi-Fi acordados
 * (os travamentos são soltos quando a mesa fecha). A conexão em si continua em [TableSession]; este serviço só a protege.
 *
 * Quem abre e fecha o serviço é o [TableSession] (ao abrir a mesa/entrar e ao fechar/sair). O botão do aviso também fecha a mesa.
 */
class TableService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            TableSession.leave() // também manda este serviço parar; quem sai de propósito não volta sozinho
            stopSelf()
            return START_NOT_STICKY
        }
        val asHost = intent?.getStringExtra(EXTRA_MODE) == "host"
        createChannel()
        val notification = buildNotification(asHost)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        acquireLocks()
        // Se o Android matar o app, a mesa some junto (a conexão vive no processo): não adianta reiniciar só o serviço.
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        releaseLocks()
        super.onDestroy()
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(CHANNEL_ID, "Mesa em rede", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Aviso fixo enquanto a mesa em rede está conectada."
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    @Suppress("DEPRECATION")
    private fun buildNotification(asHost: Boolean): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, TableService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_mesa)
            .setContentTitle("Mesa conectada")
            .setContentText(
                if (asHost) "Sua mesa está aberta. Toque para voltar ao app."
                else "Você está conectado à mesa do mestre. Toque para voltar ao app."
            )
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, if (asHost) "Fechar mesa" else "Sair da mesa", stop)
            .build()
    }

    @Suppress("DEPRECATION")
    private fun acquireLocks() {
        try {
            if (wakeLock == null) {
                val power = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "rpgsombrio:mesa").apply {
                    setReferenceCounted(false)
                    acquire(MAX_LOCK_MS) // trava de segurança: solta sozinho depois de 12 h
                }
            }
            if (wifiLock == null) {
                val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                val mode = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY else WifiManager.WIFI_MODE_FULL_HIGH_PERF
                wifiLock = wifi.createWifiLock(mode, "rpgsombrio:mesa").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        } catch (_: Exception) {
            // Sem os travamentos a mesa ainda funciona; só fica mais exposta à economia de bateria.
        }
    }

    private fun releaseLocks() {
        try { wakeLock?.takeIf { it.isHeld }?.release() } catch (_: Exception) { }
        try { wifiLock?.takeIf { it.isHeld }?.release() } catch (_: Exception) { }
        wakeLock = null
        wifiLock = null
    }

    companion object {
        private const val CHANNEL_ID = "mesa_em_rede"
        private const val NOTIFICATION_ID = 8765
        private const val PENDING_CHANNEL_ID = "pedidos_de_ficha"
        private const val PENDING_NOTIFICATION_ID = 8766
        private const val ACTION_STOP = "com.example.rpgsombrio.STOP_TABLE"
        private const val EXTRA_MODE = "mode"
        private const val MAX_LOCK_MS = 12L * 60 * 60 * 1000

        /** Liga a proteção da mesa. Se o Android não permitir agora, a mesa segue funcionando como antes (só sem a proteção). */
        fun start(context: Context, asHost: Boolean) {
            try {
                context.startForegroundService(
                    Intent(context, TableService::class.java).putExtra(EXTRA_MODE, if (asHost) "host" else "client")
                )
            } catch (_: Exception) { }
        }

        /**
         * Mestre (0.10.9): notificação comum com o número de pedidos de ficha esperando, para quem está em outro app ou com a
         * tela apagada. [count] zero tira o aviso. Sem a permissão de notificações (Android 13+) simplesmente não aparece.
         */
        @Suppress("DEPRECATION")
        fun notifyPending(context: Context, count: Int) {
            try {
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                if (count <= 0) { manager.cancel(PENDING_NOTIFICATION_ID); return }
                val channel = NotificationChannel(PENDING_CHANNEL_ID, "Pedidos de ficha", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Avisa o mestre quando um jogador manda uma ficha que precisa de aprovação."
                }
                manager.createNotificationChannel(channel)
                val open = PendingIntent.getActivity(
                    context, 2,
                    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                val notification = Notification.Builder(context, PENDING_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_mesa)
                    .setContentTitle(if (count == 1) "1 pedido de ficha esperando" else "$count pedidos de ficha esperando")
                    .setContentText("Abra a aba Campanha para aprovar ou recusar.")
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true)
                    .build()
                manager.notify(PENDING_NOTIFICATION_ID, notification)
            } catch (_: Exception) { }
        }

        fun stop(context: Context) {
            try { context.stopService(Intent(context, TableService::class.java)) } catch (_: Exception) { }
        }
    }
}
