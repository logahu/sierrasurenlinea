package mx.com.sierrasurenlinea.chofer.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {

    private val vm: ChoferViewModel by viewModels()
    private var primeraVez = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TemaChofer {
                val ui by vm.ui.collectAsStateWithLifecycle()
                when {
                    ui.iniciando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    !ui.conSesion -> PantallaEntrar(ui, onEntrar = vm::entrar)
                    else -> PantallaTurno(ui, vm)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Al volver a la app se relee el turno: la base pudo pasar lista o cambiar la unidad.
        if (primeraVez) primeraVez = false else if (vm.ui.value.conSesion) vm.refrescar()
    }
}
