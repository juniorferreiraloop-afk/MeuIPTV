
package br.com.meuiptv

import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL

private val Fundo = Color(0xFF070B16)
private val Painel = Color(0xFF10182A)
private val Cartao = Color(0xFF17233A)
private val Azul = Color(0xFF168BFF)
private val Ciano = Color(0xFF00D9FF)
private val Roxo = Color(0xFF873DFF)
private val Branco = Color(0xFFF5F7FF)
private val Cinza = Color(0xFF9BA9C0)

data class Canal(
    val nome: String,
    val endereco: String,
    val categoria: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE

        setContent {
            MeuIPTV()
        }
    }
}

@Composable
fun MeuIPTV() {
    val contexto = LocalContext.current

    var tela by remember { mutableStateOf("Início") }
    var canais by remember { mutableStateOf(listOf<Canal>()) }
    var carregando by remember { mutableStateOf(true) }
    var erro by remember { mutableStateOf("") }
    var pesquisa by remember { mutableStateOf("") }
    var categoriaSelecionada by remember { mutableStateOf("") }
    var canalAtual by remember { mutableStateOf<Canal?>(null) }

    val preferencias = remember {
        contexto.getSharedPreferences("meuiptv", Context.MODE_PRIVATE)
    }

    var favoritos by remember {
        mutableStateOf(
            preferencias.getStringSet("favoritos", emptySet())
                ?.toSet() ?: emptySet()
        )
    }

    var ultimoCanal by remember {
        mutableStateOf(
            preferencias.getString("ultimo_canal", "") ?: ""
        )
    }

    val player = remember {
        ExoPlayer.Builder(contexto).build()
    }

    DisposableEffect(Unit) {
        onDispose {
            player.release()
        }
    }

    LaunchedEffect(Unit) {
        carregando = true
        erro = ""

        try {
            canais = withContext(Dispatchers.IO) {
                val texto = URL(
                    "https://iptv-org.github.io/iptv/index.m3u"
                ).openConnection().apply {
                    connectTimeout = 15000
                    readTimeout = 30000
                }.getInputStream().bufferedReader().use {
                    it.readText()
                }

                lerPlaylist(texto)
            }

            if (canais.isEmpty()) {
                erro = "Nenhum canal encontrado."
            }
        } catch (e: Exception) {
            erro = "Não foi possível carregar os canais. Verifique a internet."
        }

        carregando = false
    }

    fun abrirCanal(canal: Canal) {
        canalAtual = canal
        ultimoCanal = canal.nome

        preferencias.edit()
            .putString("ultimo_canal", canal.nome)
            .apply()

        tela = "Player"
    }

    fun alternarFavorito(canal: Canal) {
        val novos = favoritos.toMutableSet()

        if (novos.contains(canal.endereco)) {
            novos.remove(canal.endereco)
        } else {
            novos.add(canal.endereco)
        }

        favoritos = novos

        preferencias.edit()
            .putStringSet("favoritos", novos)
            .apply()
    }

    LaunchedEffect(tela, canalAtual) {
        if (tela == "Player" && canalAtual != null) {
            player.setMediaItem(
                MediaItem.fromUri(canalAtual!!.endereco)
            )
            player.prepare()
            player.playWhenReady = true
        } else {
            player.pause()
        }
    }

    MaterialTheme {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(Fundo)
        ) {
            MenuLateral(
                tela = tela,
                selecionar = { tela = it }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Cabecalho(tela)

                when (tela) {
                    "Início" -> TelaInicio(
                        canais = canais,
                        ultimoCanal = ultimoCanal,
                        carregando = carregando,
                        abrirCanal = { abrirCanal(it) },
                        irPara = { tela = it }
                    )

                    "TV ao vivo" -> TelaCanais(
                        canais = canais,
                        favoritos = favoritos,
                        carregando = carregando,
                        erro = erro,
                        abrirCanal = { abrirCanal(it) },
                        alternarFavorito = { alternarFavorito(it) }
                    )

                    "Categorias" -> TelaCategorias(
                        canais = canais,
                        categoriaSelecionada = categoriaSelecionada,
                        selecionarCategoria = {
                            categoriaSelecionada = it
                        },
                        abrirCanal = { abrirCanal(it) }
                    )

                    "Favoritos" -> TelaCanais(
                        canais = canais.filter {
                            favoritos.contains(it.endereco)
                        },
                        favoritos = favoritos,
                        carregando = carregando,
                        erro = "",
                        abrirCanal = { abrirCanal(it) },
                        alternarFavorito = { alternarFavorito(it) },
                        titulo = "Meus favoritos"
                    )

                    "Buscar" -> TelaBusca(
                        pesquisa = pesquisa,
                        mudarPesquisa = { pesquisa = it },
                        canais = canais.filter {
                            it.nome.contains(pesquisa, ignoreCase = true)
                        },
                        favoritos = favoritos,
                        carregando = carregando,
                        abrirCanal = { abrirCanal(it) },
                        alternarFavorito = { alternarFavorito(it) }
                    )

                    "Player" -> TelaPlayer(
                        canal = canalAtual,
                        player = player,
                        voltar = { tela = "TV ao vivo" }
                    )

                    "Configurações" -> TelaConfiguracoes()

                    "Sobre" -> TelaSobre()
                }
            }
        }
    }
}

@Composable
fun MenuLateral(
    tela: String,
    selecionar: (String) -> Unit
) {
    val opcoes = listOf(
        "Início" to "⌂",
        "TV ao vivo" to "▣",
        "Categorias" to "▦",
        "Favoritos" to "♥",
        "Buscar" to "⌕",
        "Configurações" to "⚙",
        "Sobre" to "ⓘ"
    )

    Column(
        modifier = Modifier
            .width(76.dp)
            .fillMaxHeight()
            .background(Painel)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "MEU",
            color = Branco,
            fontSize = 15.sp,
            fontWeight = FontWeight.Black
        )

        Text(
            "IPTV",
            color = Ciano,
            fontSize = 15.sp,
            fontWeight = FontWeight.Black
        )

        Spacer(Modifier.height(12.dp))

        opcoes.forEach { opcao ->
            val selecionado = tela == opcao.first

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 5.dp, vertical = 2.dp)
                    .background(
                        if (selecionado) Color(0xFF203B65)
                        else Color.Transparent,
                        RoundedCornerShape(9.dp)
                    )
                    .clickable {
                        selecionar(opcao.first)
                    }
                    .padding(vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    opcao.second,
                    color = if (selecionado) Ciano else Cinza,
                    fontSize = 18.sp
                )

                Text(
                    opcao.first,
                    color = if (selecionado) Branco else Cinza,
                    fontSize = 8.sp,
                    maxLines = 1
                )
            }
        }

        Spacer(Modifier.weight(1f))

        Text(
            "0.3.0",
            color = Cinza,
            fontSize = 8.sp
        )
    }
}

@Composable
fun Cabecalho(tela: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .background(Fundo)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            tela,
            color = Branco,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.weight(1f))

        Text(
            "MEU",
            color = Branco,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
        )

        Text(
            "IPTV",
            color = Ciano,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
        )
    }
}

@Composable
fun TelaInicio(
    canais: List<Canal>,
    ultimoCanal: String,
    carregando: Boolean,
    abrirCanal: (Canal) -> Unit,
    irPara: (String) -> Unit
) {
    val categorias = canais
        .map { it.categoria }
        .distinct()
        .sorted()
        .take(12)

    val ultimo = canais.find { it.nome == ultimoCanal }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 5.dp)
    ) {
        if (ultimo != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .background(Cartao, RoundedCornerShape(10.dp))
                    .clickable { abrirCanal(ultimo) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("▶", color = Ciano, fontSize = 17.sp)

                Spacer(Modifier.width(10.dp))

                Column(Modifier.weight(1f)) {
                    Text(
                        "Continue assistindo",
                        color = Cinza,
                        fontSize = 9.sp
                    )
                    Text(
                        ultimo.nome,
                        color = Branco,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    "ASSISTIR",
                    color = Ciano,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(7.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "TV AO VIVO",
                color = Branco,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.weight(1f))

            TextButton(
                onClick = { irPara("TV ao vivo") },
                contentPadding = PaddingValues(4.dp)
            ) {
                Text("VER TODOS  ›", color = Ciano, fontSize = 9.sp)
            }
        }

        if (carregando) {
            Box(
                Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Ciano)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 105.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(canais.take(18)) { canal ->
                    CartaoCanal(
                        canal = canal,
                        favorito = false,
                        abrir = { abrirCanal(canal) },
                        favoritoClick = {}
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "CATEGORIAS",
                color = Branco,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.weight(1f))

            TextButton(
                onClick = { irPara("Categorias") },
                contentPadding = PaddingValues(4.dp)
            ) {
                Text("VER TODAS  ›", color = Ciano, fontSize = 9.sp)
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            items(categorias.take(8)) { categoria ->
                Box(
                    modifier = Modifier
                        .width(105.dp)
                        .height(34.dp)
                        .background(
                            Color(0xFF203657),
                            RoundedCornerShape(8.dp)
                        )
                        .clickable {
                            irPara("Categorias")
                        }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        categoria,
                        color = Branco,
                        fontSize = 9.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun CartaoCanal(
    canal: Canal,
    favorito: Boolean,
    abrir: () -> Unit,
    favoritoClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Cartao, RoundedCornerShape(9.dp))
            .clickable { abrir() }
            .padding(7.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(29.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(Azul, Roxo)
                        ),
                        RoundedCornerShape(7.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text("▶", color = Branco, fontSize = 13.sp)
            }

            Spacer(Modifier.width(7.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    canal.nome,
                    color = Branco,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    maxLines = 1
                )

                Text(
                    canal.categoria,
                    color = Cinza,
                    fontSize = 8.sp,
                    maxLines = 1
                )
            }

            if (favorito) {
                Text(
                    "♥",
                    color = Roxo,
                    modifier = Modifier.clickable {
                        favoritoClick()
                    }
                )
            }
        }
    }
}

@Composable
fun TelaCanais(
    canais: List<Canal>,
    favoritos: Set<String>,
    carregando: Boolean,
    erro: String,
    abrirCanal: (Canal) -> Unit,
    alternarFavorito: (Canal) -> Unit,
    titulo: String = "Canais disponíveis"
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                titulo,
                color = Branco,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.weight(1f))

            Text(
                "${canais.size} canais",
                color = Cinza,
                fontSize = 10.sp
            )
        }

        when {
            carregando -> {
                Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Ciano)
                }
            }

            erro.isNotBlank() -> {
                Text(erro, color = Color.Red, fontSize = 11.sp)
            }

            canais.isEmpty() -> {
                Text(
                    "Nenhum canal encontrado.",
                    color = Cinza,
                    fontSize = 11.sp
                )
            }

            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 125.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    items(canais) { canal ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Cartao,
                                    RoundedCornerShape(9.dp)
                                )
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "▶",
                                color = Ciano,
                                modifier = Modifier.clickable {
                                    abrirCanal(canal)
                                }
                            )

                            Spacer(Modifier.width(7.dp))

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        abrirCanal(canal)
                                    }
                            ) {
                                Text(
                                    canal.nome,
                                    color = Branco,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    maxLines = 1
                                )

                                Text(
                                    canal.categoria,
                                    color = Cinza,
                                    fontSize = 8.sp,
                                    maxLines = 1
                                )
                            }

                            Text(
                                if (favoritos.contains(canal.endereco))
                                    "♥" else "♡",
                                color = Roxo,
                                fontSize = 17.sp,
                                modifier = Modifier.clickable {
                                    alternarFavorito(canal)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TelaCategorias(
    canais: List<Canal>,
    categoriaSelecionada: String,
    selecionarCategoria: (String) -> Unit,
    abrirCanal: (Canal) -> Unit
) {
    val categorias = canais
        .map { it.categoria }
        .distinct()
        .sorted()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        Text(
            "CATEGORIAS",
            color = Branco,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(7.dp))

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            categorias.forEach { categoria ->
                FilterChip(
                    selected = categoriaSelecionada == categoria,
                    onClick = {
                        selecionarCategoria(
                            if (categoriaSelecionada == categoria)
                                "" else categoria
                        )
                    },
                    label = {
                        Text(categoria, fontSize = 9.sp)
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF244C7E),
                        selectedLabelColor = Branco,
                        labelColor = Cinza
                    )
                )
            }
        }

        val lista = if (categoriaSelecionada.isBlank()) {
            canais
        } else {
            canais.filter {
                it.categoria == categoriaSelecionada
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 125.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            items(lista) { canal ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Cartao, RoundedCornerShape(9.dp))
                        .clickable { abrirCanal(canal) }
                        .padding(9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("▶", color = Ciano, fontSize = 12.sp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        canal.nome,
                        color = Branco,
                        fontSize = 9.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun TelaBusca(
    pesquisa: String,
    mudarPesquisa: (String) -> Unit,
    canais: List<Canal>,
    favoritos: Set<String>,
    carregando: Boolean,
    abrirCanal: (Canal) -> Unit,
    alternarFavorito: (Canal) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
    ) {
        OutlinedTextField(
            value = pesquisa,
            onValueChange = mudarPesquisa,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 58.dp),
            singleLine = true,
            label = { Text("Pesquisar canal", fontSize = 10.sp) },
            placeholder = { Text("Digite o nome...", fontSize = 10.sp) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Branco,
                unfocusedTextColor = Branco,
                focusedBorderColor = Ciano,
                unfocusedBorderColor = Cinza,
                focusedLabelColor = Ciano
            )
        )

        Spacer(Modifier.height(5.dp))

        Box(Modifier.weight(1f)) {
            TelaCanais(
                canais = canais,
                favoritos = favoritos,
                carregando = carregando,
                erro = "",
                abrirCanal = abrirCanal,
                alternarFavorito = alternarFavorito,
                titulo = "Resultados"
            )
        }
    }
}

@Composable
fun TelaPlayer(
    canal: Canal?,
    player: ExoPlayer,
    voltar: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Fundo)
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                canal?.nome ?: "Player",
                color = Branco,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )

            TextButton(
                onClick = voltar,
                contentPadding = PaddingValues(
                    horizontal = 8.dp,
                    vertical = 0.dp
                )
            ) {
                Text(
                    "VOLTAR",
                    color = Ciano,
                    fontSize = 10.sp
                )
            }
        }

        AndroidView(
            factory = { contexto ->
                PlayerView(contexto).apply {
                    this.player = player
                    useController = true
                    controllerShowTimeoutMs = 2500
                    controllerHideOnTouch = true
                    setShowBuffering(
                        PlayerView.SHOW_BUFFERING_WHEN_PLAYING
                    )
                    keepScreenOn = true
                }
            },
            update = { view ->
                view.player = player
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.Black)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "●",
                color = Ciano,
                fontSize = 8.sp
            )

            Spacer(Modifier.width(5.dp))

            Text(
                "REPRODUZINDO",
                color = Cinza,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.weight(1f))

            Text(
                "MEU IPTV",
                color = Ciano,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun TelaConfiguracoes() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(15.dp)
    ) {
        TituloSecao(
            "Configurações",
            "Preferências do aplicativo"
        )

        Spacer(Modifier.height(10.dp))

        CartaoInformacao("Aparência", "Tema escuro")
        CartaoInformacao("Aplicativo", "MeuIPTV")
        CartaoInformacao("Versão", "0.3.0")
    }
}

@Composable
fun TelaSobre() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(15.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "MEU IPTV",
            color = Ciano,
            fontSize = 25.sp,
            fontWeight = FontWeight.Black
        )

        Text(
            "Seu entretenimento em um só lugar.",
            color = Cinza,
            fontSize = 11.sp
        )

        Spacer(Modifier.height(8.dp))

        Text(
            "Aplicativo de reprodução de canais IPTV.",
            color = Branco,
            fontSize = 10.sp
        )
    }
}

@Composable
fun TituloSecao(
    titulo: String,
    subtitulo: String
) {
    Column {
        Text(
            titulo,
            color = Branco,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            subtitulo,
            color = Cinza,
            fontSize = 9.sp
        )
    }
}

@Composable
fun CartaoInformacao(
    titulo: String,
    descricao: String
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 7.dp),
        colors = CardDefaults.cardColors(
            containerColor = Cartao
        ),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(Modifier.padding(11.dp)) {
            Text(
                titulo,
                color = Ciano,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            )

            Spacer(Modifier.height(3.dp))

            Text(
                descricao,
                color = Branco,
                fontSize = 10.sp
            )
        }
    }
}

fun lerPlaylist(texto: String): List<Canal> {
    val linhas = texto.lines()
    val resultado = mutableListOf<Canal>()

    var nome = ""
    var categoria = "Outros"

    for (linhaOriginal in linhas) {
        val linha = linhaOriginal.trim()

        if (linha.startsWith("#EXTINF", ignoreCase = true)) {
            nome = linha.substringAfterLast(",").trim()

            val grupo = Regex("""group-title="([^"]+)"""")
                .find(linha)

            categoria = grupo?.groupValues?.get(1) ?: "Outros"

            if (nome.isBlank()) {
                nome = "Canal"
            }
        } else if (
            linha.isNotBlank() &&
            !linha.startsWith("#") &&
            nome.isNotBlank()
        ) {
            resultado.add(
                Canal(
                    nome = nome,
                    endereco = linha,
                    categoria = categoria
                )
            )

            nome = ""
            categoria = "Outros"
        }
    }

    return resultado
}
