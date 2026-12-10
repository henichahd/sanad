// Entry point: loads settings and starts the background service.
package tn.sanad.cheffe

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme

class MainActivity : ComponentActivity() {

    private val demandePermissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            demarrerSiPossible()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Textes.charger(this)
        Voix.charger(this)
        Stockage.charger(this)
        setContent {
            MaterialTheme {
                AvecLangue { Application() }
            }
        }
        demandePermissions.launch(Permissions.necessaires())
    }

    override fun onResume() {
        super.onResume()
        demarrerSiPossible()
    }

    private fun demarrerSiPossible() {
        if (Permissions.bluetoothOk(this)) SanadService.demarrer(this)
    }
}
