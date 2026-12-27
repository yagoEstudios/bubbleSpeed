package com.speed.flotante

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

const val PREFS = "speed"
const val KEY_SPEED_SIZE = "speedSize"
const val KEY_LIMIT_SIZE = "limitSize"
const val KEY_MOVABLE = "movable"
const val KEY_LIMIT_SIDE = "limitSide"
const val SIDE_RIGHT = 0
const val SIDE_LEFT = 1
const val SIDE_TOP = 2
const val SIDE_BOTTOM = 3
const val DEFAULT_SIZE = 80
const val MIN_SIZE = 30
const val MAX_SIZE = 250

fun hasLocation(context: Context) =
    context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (24 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        root.addView(Button(this).apply {
            text = "Iniciar"
            setOnClickListener { start() }
        })
        root.addView(Button(this).apply {
            text = "Parar"
            setOnClickListener { stopService(Intent(context, OverlayService::class.java)) }
        })
        root.addView(Switch(this).apply {
            val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            text = "Mover burbujas"
            isChecked = prefs.getBoolean(KEY_MOVABLE, true)
            setPadding(0, pad, 0, 0)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(KEY_MOVABLE, on).apply() }
        })
        addSideChooser(root)
        addSizeSlider(root, "Burbuja de velocidad", KEY_SPEED_SIZE)
        addSizeSlider(root, "Burbuja de límite", KEY_LIMIT_SIZE)
        root.addView(TextView(this).apply {
            text = "Límites: © colaboradores de OpenStreetMap"
            setPadding(0, pad, 0, 0)
        })
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun addSideChooser(root: LinearLayout) {
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        root.addView(TextView(this).apply {
            text = "Posición del límite respecto a la velocidad"
            setPadding(0, 48, 0, 0)
        })
        root.addView(RadioGroup(this).apply {
            listOf(
                SIDE_RIGHT to "Derecha",
                SIDE_LEFT to "Izquierda",
                SIDE_TOP to "Arriba",
                SIDE_BOTTOM to "Abajo",
            ).forEach { (side, name) ->
                addView(RadioButton(context).apply {
                    id = side + 1 // los ids de vista deben ser positivos
                    text = name
                })
            }
            check(prefs.getInt(KEY_LIMIT_SIDE, SIDE_RIGHT) + 1)
            setOnCheckedChangeListener { _, id -> prefs.edit().putInt(KEY_LIMIT_SIDE, id - 1).apply() }
        })
    }

    private fun addSizeSlider(root: LinearLayout, name: String, key: String) {
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val size = prefs.getInt(key, DEFAULT_SIZE)
        val label = TextView(this).apply {
            text = "$name: $size dp"
            setPadding(0, 48, 0, 16)
        }
        root.addView(label)
        root.addView(SeekBar(this).apply {
            max = MAX_SIZE - MIN_SIZE
            progress = size - MIN_SIZE
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    label.text = "$name: ${value + MIN_SIZE} dp"
                    prefs.edit().putInt(key, value + MIN_SIZE).apply()
                }
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) {}
            })
        })
    }

    /** Pide lo que falte para mostrar las burbujas; devuelve true si ya está todo. */
    private fun checkPermissions(): Boolean {
        if (!hasLocation(this)) {
            toast("Permite la ubicación precisa y vuelve a pulsar")
            requestPermissions(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.POST_NOTIFICATIONS,
                ), 1
            )
        } else if (!Settings.canDrawOverlays(this)) {
            toast("Permite mostrar sobre otras apps y vuelve a pulsar")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } else {
            return true
        }
        return false
    }

    private fun start() {
        if (checkPermissions()) startForegroundService(Intent(this, OverlayService::class.java))
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
