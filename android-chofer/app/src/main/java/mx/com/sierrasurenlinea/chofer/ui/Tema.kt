package mx.com.sierrasurenlinea.chofer.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Los colores del sitio (theme_color y background_color del manifest web). */
private val Verde = Color(0xFF2F6B4F)
private val Crema = Color(0xFFFBF7F2)
private val Naranja = Color(0xFFE07A1F)

private val Colores = lightColorScheme(
    primary = Verde,
    onPrimary = Color.White,
    secondary = Naranja,
    onSecondary = Color.White,
    background = Crema,
    surface = Color.White,
    error = Color(0xFFB3261E),
)

@Composable
fun TemaChofer(contenido: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colores, content = contenido)
}
