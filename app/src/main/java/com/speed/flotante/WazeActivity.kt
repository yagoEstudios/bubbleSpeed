package com.speed.flotante

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast

/** Pantalla invisible que pone las burbujas y lanza Waze: desde su icono, o desde Maps Rápido con un link de destino. */
class WazeActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!hasLocation(this) || !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Abre Velocímetro flotante y da los permisos", Toast.LENGTH_LONG).show()
        } else if (!OverlayService.running) {
            startForegroundService(Intent(this, OverlayService::class.java))
        }
        val waze = if (intent.data != null) Intent(Intent.ACTION_VIEW, intent.data).setPackage("com.waze")
        else packageManager.getLaunchIntentForPackage("com.waze")
        try {
            startActivity(waze ?: throw ActivityNotFoundException())
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Waze no está instalado", Toast.LENGTH_LONG).show()
        }
        finish()
    }
}
