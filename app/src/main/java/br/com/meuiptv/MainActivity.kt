
package br.com.meuiptv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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

private val fundo = Color(0xFF0B1020)
private val cartao = Color(0xFF18233A)
private val azul = Color(0xFF3478F6)

@Composable
fun MeuIPTVApp() {
    val context = LocalContext.current
    val preferencias = remember {
        context.getSharedPreferences("meuiptv", 0)
    }

    val link = "https://iptv-org.github.io/iptv/index.m3u"

    var canais by remember { mutableStateOf(emptyList<Canal>()) }
    var carregando by remember { mutableStateOf(false) }
    var iniciado by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf("") }

    var tela by remember { mutableStateOf("Início") }
    var selecionado by remember { mutableStateOf<Canal?>(null) }
    var pesquisa by remember { mutableStateOf("") }
    var categoria by remember { mutableStateOf("") }

    val favoritos = remember {
        mutableStateListOf<String>().apply {
            addAll(preferencias.getStringSet("favoritos", emptySet()) ?: emptySet())
        }
    }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build()
    }

    DisposableEffect(Unit) {
        onDispose {
            exoPlayer.release()
        }
    }

    LaunchedEffect(Unit) {
        val nome = preferencias.getString("ultimo_nome", null)
        val endereco = preferencias.getString("ultimo_endereco", null)

        if (!nome.isNullOrBlank() && !endereco.isNullOrBlank()) {
            selecionado = Canal(nome, endereco)
        }
    }

    LaunchedEffect(selecionado) {
        selecionado?.let { canal ->
            exoPlayer.setMediaItem(MediaItem.fromUri(canal.endereco))
            exoPlayer.prepare()
            exoPlayer.play()

            preferencias.edit()
                .putString("ultimo_nome", canal.nome)
                .putString("ultimo_endereco", canal.endereco)
                .apply()
        }
    }

    LaunchedEffect(iniciado) {
        if (iniciado && canais.isEmpty()) {
            carregando = true
            erro = ""

            try {
                val lista = withContext(Dispatchers.IO) {
                    val linhas = URL(link).openStream()
                        .bufferedReader()
                        .use { it.readLines() }

                    val resultado = mutableListOf<Canal>()
                    var nome = ""

                    for (linhaOriginal in linhas) {
                        val linha = linhaOriginal.trim()

                        if (linha.startsWith("#EXTINF:")) {
                            nome = linha.substringAfterLast(",").trim()
                        } else if (
                            linha.startsWith("http://") ||
                            linha.startsWith("https://")
                        ) {
                            if (nome.isNotEmpty()) {
                                resultado.add(Canal(nome, linha))
                                nome = ""
                            }
                        }
                    }
                    resultado
                }

                canais = lista
                if (lista.isEmpty()) {
                    erro = "Nenhum canal encontrado."
                }
            } catch (e: Exception) {
                erro = "Erro ao carregar. Verifique sua internet."
            }

            carregando = false
        }
    }

    fun abrirCanal(canal: Canal) {
        selecionado = canal
        tela = "Player"
    }

    val canaisExibidos = when (tela) {
        "Favoritos" -> canais.filter { favoritos.contains(it.endereco) }
        "Busca" -> canais.filter {
            it.nome.contains(pesquisa, ignoreCase = true)
        }
        "TV ao vivo" -> if (categoria.isEmpty()) canais
            else canais.filter {
                it.nome.contains(categoria, ignoreCase = true)
            }
        else -> canais
    }

    MaterialTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = fundo
        ) {
            Scaffold(
                containerColor = fundo,
                bottomBar = {
                    NavigationBar(
                        containerColor = cartao
                    ) {
                        listOf(
                            "Início",
                            "TV ao vivo",
                            "Favoritos",
                            "Busca"
                        ).forEach { nome ->
                            NavigationBarItem(
                                selected = tela == nome,
                                onClick = {
                                    tela = nome
                                    if (nome == "TV ao vivo" && !iniciado) {
                                        iniciado = true
                                    }
                                },
                                icon = {
                                    Text(
                                        when (nome) {
                                            "Início" -> "⌂"
                                            "TV ao vivo" -> "▶"
                                            "Favoritos" -> "★"
                                            else -> "⌕"
                                        }
                                    )
                                },
                                label = { Text(nome) }
                            )
                        }
                    }
                }
            ) { espaco ->

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(espaco)
                        .padding(horizontal = 16.dp)
                ) {

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                "MeuIPTV",
                                color = Color.White,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Sua televisão em um só lugar",
                                color = Color.LightGray
                            )
                        }

                        Text(
                            "● ONLINE",
                            color = Color(0xFF4ADE80),
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    when (tela) {

                        "Início" -> {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                item {
                                    Text(
                                        "Bem-vindo!",
                                        color = Color.White,
                                        style = MaterialTheme.typography.headlineSmall
                                    )
                                    Text(
                                        "Escolha o que deseja assistir.",
                                        color = Color.LightGray
                                    )
                                }

                                item {
                                    Text(
                                        "Continuar assistindo",
                                        color = Color.White,
                                        style = MaterialTheme.typography.titleLarge
                                    )

                                    Spacer(Modifier.height(8.dp))

                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = cartao
                                        ),
                                        shape = RoundedCornerShape(18.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp)
                                        ) {
                                            if (selecionado != null) {
                                                AndroidView(
                                                    factory = { ctx ->
                                                        PlayerView(ctx).apply {
                                                            player = exoPlayer
                                                            useController = true
                                                        }
                                                    },
                                                    update = {
                                                        it.player = exoPlayer
                                                    },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(170.dp)
                                                )

                                                Spacer(Modifier.height(8.dp))

                                                Text(
                                                    selecionado!!.nome,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold
                                                )

                                                Button(
                                                    onClick = {
                                                        tela = "Player"
                                                    },
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text("Continuar assistindo")
                                                }
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(150.dp)
                                                        .background(
                                                            Color(0xFF101A30),
                                                            RoundedCornerShape(12.dp)
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        "▶",
                                                        color = Color.White,
                                                        style = MaterialTheme.typography.displayLarge
                                                    )
                                                }

                                                Spacer(Modifier.height(8.dp))

                                                Text(
                                                    "Você ainda não assistiu nenhum canal.",
                                                    color = Color.White
                                                )

                                                Button(
                                                    onClick = {
                                                        iniciado = true
                                                        tela = "TV ao vivo"
                                                    },
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text("Assistir TV")
                                                }
                                            }
                                        }
                                    }
                                }

                                item {
                                    Text(
                                        "Explore o aplicativo",
                                        color = Color.White,
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                }

                                item {
                                    MenuCard("📺", "TV ao vivo", "Veja os canais disponíveis") {
                                        iniciado = true
                                        tela = "TV ao vivo"
                                    }
                                }

                                item {
                                    MenuCard("▦", "Categorias", "Explore os canais por categoria") {
                                        tela = "Categorias"
                                    }
                                }

                                item {
                                    MenuCard("★", "Favoritos", "Seus canais preferidos") {
                                        tela = "Favoritos"
                                    }
                                }

                                item {
                                    MenuCard("⚙", "Configurações", "Ajustes do aplicativo") {
                                        tela = "Configurações"
                                    }
                                }

                                item {
                                    MenuCard("ⓘ", "Sobre", "Informações do MeuIPTV") {
                                        tela = "Sobre"
                                    }
                                }
                            }
                        }

                        "TV ao vivo", "Favoritos" -> {
                            Text(
                                tela,
                                color = Color.White,
                                style = MaterialTheme.typography.headlineSmall
                            )

                            Spacer(Modifier.height(8.dp))

                            if (carregando) {
                                CircularProgressIndicator(color = Color.White)
                                Text("Carregando canais...", color = Color.White)
                            }

                            if (erro.isNotEmpty()) {
                                Text(erro, color = Color.Red)
                            }

                            if (!carregando && canaisExibidos.isEmpty()) {
                                Text(
                                    "Nenhum canal disponível nesta lista.",
                                    color = Color.LightGray
                                )
                            }

                            LazyColumn {
                                items(canaisExibidos) { canal ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                abrirCanal(canal)
                                            }
                                            .padding(vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("▶", color = azul)
                                        Spacer(Modifier.width(12.dp))

                                        Text(
                                            canal.nome,
                                            color = Color.White,
                                            modifier = Modifier.weight(1f)
                                        )

                                        Text(
                                            if (favoritos.contains(canal.endereco)) "★" else "☆",
                                            color = Color(0xFFFFD166),
                                            modifier = Modifier.clickable {
                                                if (favoritos.contains(canal.endereco)) {
                                                    favoritos.remove(canal.endereco)
                                                } else {
                                                    favoritos.add(canal.endereco)
                                                }

                                                preferencias.edit()
                                                    .putStringSet(
                                                        "favoritos",
                                                        favoritos.toSet()
                                                    )
                                                    .apply()
                                            }.padding(8.dp)
                                        )
                                    }
                                    HorizontalDivider(color = Color.DarkGray)
                                }
                            }
                        }

                        "Player" -> {
                            Text(
                                selecionado?.nome ?: "Player",
                                color = Color.White,
                                style = MaterialTheme.typography.headlineSmall
                            )

                            Spacer(Modifier.height(12.dp))

                            if (selecionado != null) {
                                AndroidView(
                                    factory = { ctx ->
                                        PlayerView(ctx).apply {
                                            player = exoPlayer
                                            useController = true
                                        }
                                    },
                                    update = {
                                        it.player = exoPlayer
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(240.dp)
                                )

                                Spacer(Modifier.height(12.dp))

                                Button(
                                    onClick = {
                                        if (favoritos.contains(selecionado!!.endereco)) {
                                            favoritos.remove(selecionado!!.endereco)
                                        } else {
                                            favoritos.add(selecionado!!.endereco)
                                        }

                                        preferencias.edit()
                                            .putStringSet("favoritos", favoritos.toSet())
                                            .apply()
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        if (favoritos.contains(selecionado!!.endereco))
                                            "★ Remover dos favoritos"
                                        else "☆ Adicionar aos favoritos"
                                    )
                                }
                            } else {
                                Text("Escolha um canal na lista de TV ao vivo.", color = Color.White)
                            }
                        }

                        "Categorias" -> {
                            Text(
                                "Categorias",
                                color = Color.White,
                                style = MaterialTheme.typography.headlineSmall
                            )

                            Spacer(Modifier.height(12.dp))

                            val categorias = listOf(
                                "Brasil",
                                "News",
                                "Sports",
                                "Movies",
                                "Music",
                                "Kids",
                                "Documentary"
                            )

                            categorias.forEach { nome ->
                                MenuCard("▦", nome, "Ver canais desta categoria") {
                                    categoria = nome
                                    iniciado = true
                                    tela = "TV ao vivo"
                                }
                            }
                        }

                        "Busca" -> {
                            Text(
                                "Buscar canais",
                                color = Color.White,
                                style = MaterialTheme.typography.headlineSmall
                            )

                            OutlinedTextField(
                                value = pesquisa,
                                onValueChange = { pesquisa = it },
                                label = { Text("Digite o nome do canal") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )

                            Spacer(Modifier.height(12.dp))

                            if (!iniciado) iniciado = true

                            LazyColumn {
                                items(canaisExibidos) { canal ->
                                    Text(
                                        canal.nome,
                                        color = Color.White,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                abrirCanal(canal)
                                            }
                                            .padding(14.dp)
                                    )
                                    HorizontalDivider(color = Color.DarkGray)
                                }
                            }
                        }

                        "Configurações" -> {
                            Text(
                                "Configurações",
                                color = Color.White,
                                style = MaterialTheme.typography.headlineSmall
                            )

                            Spacer(Modifier.height(16.dp))

                            Text(
                                "MeuIPTV",
                                color = Color.White,
                                style = MaterialTheme.typography.titleLarge
                            )

                            Text(
                                "Aplicativo de televisão pela internet.",
                                color = Color.LightGray
                            )

                            Spacer(Modifier.height(16.dp))

                            Button(
                                onClick = {
                                    iniciado = false
                                    canais = emptyList()
                                    erro = ""
                                    iniciado = true
                                }
                            ) {
                                Text("Atualizar lista de canais")
                            }
                        }

                        "Sobre" -> {
                            Text(
                                "Sobre o MeuIPTV",
                                color = Color.White,
                                style = MaterialTheme.typography.headlineSmall
                            )

                            Spacer(Modifier.height(16.dp))

                            Text(
                                "MeuIPTV",
                                color = Color.White,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold
                            )

                            Text(
                                "Sua televisão em um só lugar.",
                                color = Color.LightGray
                            )

                            Spacer(Modifier.height(12.dp))

                            Text(
                                "Versão 0.2.0",
                                color = Color.LightGray
                            )

                            Text(
                                "Os canais dependem da disponibilidade das transmissões públicas e da sua conexão com a internet.",
                                color = Color.LightGray
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    if (tela != "Início" &&
                        tela != "TV ao vivo" &&
                        tela != "Favoritos" &&
                        tela != "Busca"
                    ) {
                        TextButton(
                            onClick = { tela = "Início" }
                        ) {
                            Text("← Voltar ao início")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MenuCard(
    simbolo: String,
    titulo: String,
    descricao: String,
    aoClicar: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { aoClicar() },
        colors = CardDefaults.cardColors(
            containerColor = cartao
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                simbolo,
                color = Color.White,
                style = MaterialTheme.typography.headlineMedium
            )

            Spacer(Modifier.width(14.dp))

            Column {
                Text(
                    titulo,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    descricao,
                    color = Color.LightGray
                )
            }
        }
    }
}
