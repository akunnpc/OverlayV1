package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val overlayPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            updateUiState()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupListeners()
        updateUiState()
    }

    override fun onResume() {
        super.onResume()
        updateUiState()
    }

    private fun setupListeners() {
        binding.btnGrantPermission.setOnClickListener {
            if (!hasOverlayPermission()) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                overlayPermissionLauncher.launch(intent)
            } else {
                Toast.makeText(this, "Overlay permission is already granted!", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnToggleOverlay.setOnClickListener {
            if (!hasOverlayPermission()) {
                Toast.makeText(this, "Please grant overlay permission first!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val serviceIntent = Intent(this, OverlayService::class.java)
            if (OverlayService.isRunning) {
                stopService(serviceIntent)
                Toast.makeText(this, "Floating Overlay Stopped", Toast.LENGTH_SHORT).show()
            } else {
                ContextCompat.startForegroundService(this, serviceIntent)
                Toast.makeText(this, "Floating Overlay Started!", Toast.LENGTH_SHORT).show()
            }
            binding.root.postDelayed({ updateUiState() }, 300)
        }
    }

    private fun hasOverlayPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(this)
        } else {
            true
        }
    }

    private fun updateUiState() {
        val permissionGranted = hasOverlayPermission()

        if (permissionGranted) {
            binding.btnGrantPermission.text = "Permission Granted"
            binding.btnGrantPermission.setIconResource(R.drawable.ic_check_circle)
            binding.btnGrantPermission.isEnabled = false
            binding.btnGrantPermission.alpha = 0.7f
            binding.tvPermissionDesc.text = "Overlay permission is active. You can start the floating bubble now!"
            binding.btnToggleOverlay.isEnabled = true
        } else {
            binding.btnGrantPermission.text = getString(R.string.grant_permission)
            binding.btnGrantPermission.setIconResource(R.drawable.ic_check_circle)
            binding.btnGrantPermission.isEnabled = true
            binding.btnGrantPermission.alpha = 1.0f
            binding.tvPermissionDesc.text = getString(R.string.permission_description)
            binding.btnToggleOverlay.isEnabled = false
        }

        if (OverlayService.isRunning) {
            binding.tvStatus.text = getString(R.string.overlay_active)
            binding.tvStatus.setTextColor(ContextCompat.getColor(this, R.color.m3_primary))
            binding.btnToggleOverlay.text = getString(R.string.stop_overlay)
            binding.btnToggleOverlay.setIconResource(R.drawable.ic_stop)
            binding.btnToggleOverlay.setBackgroundColor(ContextCompat.getColor(this, R.color.m3_primary_container))
            binding.btnToggleOverlay.setTextColor(ContextCompat.getColor(this, R.color.m3_on_primary_container))
            binding.btnToggleOverlay.setIconTintResource(R.color.m3_on_primary_container)
        } else {
            binding.tvStatus.text = getString(R.string.overlay_inactive)
            binding.tvStatus.setTextColor(android.graphics.Color.parseColor("#FFB4AB"))
            binding.btnToggleOverlay.text = getString(R.string.start_overlay)
            binding.btnToggleOverlay.setIconResource(R.drawable.ic_play)
            binding.btnToggleOverlay.setBackgroundColor(ContextCompat.getColor(this, R.color.m3_primary))
            binding.btnToggleOverlay.setTextColor(ContextCompat.getColor(this, R.color.m3_on_primary))
            binding.btnToggleOverlay.setIconTintResource(R.color.m3_on_primary)
        }
    }
}
