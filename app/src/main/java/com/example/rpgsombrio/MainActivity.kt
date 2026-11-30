package com.example.rpgsombrio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.rpgsombrio.data.SheetStore
import com.example.rpgsombrio.ui.RpgApp
import com.example.rpgsombrio.ui.campaign.SheetSync
import com.example.rpgsombrio.ui.theme.RpgPalette

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        RpgPalette.init(this)
        // 0.10.8: o jogador manda a ficha ao mestre sozinho quando ela muda, e pergunta pelas decisões de tempos em tempos.
        SheetStore.onCharactersSaved = { SheetSync.scheduleAutoSync(it) }
        SheetSync.startPeriodic(getSharedPreferences("rpg_local", MODE_PRIVATE))
        enableEdgeToEdge()
        setContent { RpgApp() }
    }
}
