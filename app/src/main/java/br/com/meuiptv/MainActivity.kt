
package br.com.meuiptv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL

data class Canal(val nome: String, val endereco: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MeuIPTVApp()
        }
    }
}

@Composable
fun MeuIPTVApp() {
    val context = LocalContext.current
    val link = "https://iptv-org.github.io/iptv/index.m3u"

    var canais by remember { mutableStateOf(emptyList<Canal>()) }
    var carregando by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf("") }
    var selecionado by remember { mutableStateOf<Canal?>(null) }

    val player = remember {
        ExoPlayer.Builder(context).build()
    }

    DisposableEffect(Unit) {
        onDispose {
            player.release()
        }
    }

    LaunchedEffect(selecionado) {
        selecionado?.let {
            player.setMediaItem(MediaItem.fromUri(it.endereco))
            player.prepare()
            player.play()
        }
    }

    suspend fun carregarLista() {
        carregando = true
        erro = ""
        try {
            val resultado = withContext(Dispatchers.IO) {
                val linhas = URL(link).openStream()
                    .bufferedReader()
                    .use { it.readLines() }

                val lista = mutableListOf<Canal>()
                var nome = ""

                for (linha in linhas) {
                    when {
                        linha.startsWith("#EXTINF:") -> {
                            nome = linha.substringAfterLast(",").trim()
                        }
                        linha.startsWith("http") && nome.isNotEmpty() -> {
                            lista.add(Canal(nome, linha.trim()))
                            nome = ""
                        }
                    }
                }
                lista
            }
            canais = resultado
            if (resultado.isEmpty()) erro = "Nenhum canal encontrado."
        } catch (e: Exception) {
            erro = "Não foi possível carregar a lista. Verifique sua internet."
        }
        carregando = false
    }

    MaterialTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF101820)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "MeuIPTV",
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White
                )

                Spacer(Modifier.height(12.dp))

                Button(
                    onClick = {
                        player.stop()
                        selecionado = null
                        canais = emptyList()
                        erro = ""
                        carregando = true
                    }.let { {} }
                ) {
                    Text(" ")
                }

                Button(
                    onClick = {
                        carregando = true
                    }
                ) {
                    Text("Assistir TV")
                }

                LaunchedEffect(carregando) {
                    if (carregando && canais.isEmpty()) carregarLista()
                }

                if (carregando) {
                    CircularProgressIndicator(color = Color.White)
                    Text("Carregando canais...", color = Color.White)
                }

                if (erro.isNotEmpty()) {
                    Text(erro, color = Color.Red)
                }

                selecionado?.let { canal ->
                    Text(
                        "Assistindo: ${canal.nome}",
                        color = Color.White
                    )

                    AndroidView(
                        factory = {
                            PlayerView(it).apply {
                                this.player = player
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                    )
                }

                Text(
                    "Lista de canais",
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge
                )

                LazyColumn {
                    items(canais) { canal ->
                        Text(
                            text = canal.nome,
                            color = Color.White,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selecionado = canal
                                }
                                .padding(12.dp)
                        )
                        HorizontalDivider(color = Color.Gray)
                    }
                }
            }
        }
    }
}
