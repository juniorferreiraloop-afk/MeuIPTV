package br.com.meuiptv

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
            .width(112.dp)
            .fillMaxHeight()
            .background(Painel)
            .padding(vertical = 13.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "MEU",
            color = Branco,
            fontSize = 19.sp,
            fontWeight = FontWeight.Black
        )
        Text(
            "IPTV",
            color = Ciano,
            fontSize = 19.sp,
            fontWeight = FontWeight.Black
        )

        Spacer(Modifier.height(25.dp))

        opcoes.forEach { opcao ->
            val selecionado = tela == opcao.first

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 9.dp, vertical = 4.dp)
                    .background(
                        if (selecionado) Color(0xFF203B65)
                        else Color.Transparent,
                        RoundedCornerShape(12.dp)
                    )
                    .clickable {
                        selecionar(opcao.first)
                    }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    opcao.second,
                    color = if (selecionado) Ciano else Cinza,
                    fontSize = 21.sp
                )
                Text(
                    opcao.first,
                    color = if (selecionado) Branco else Cinza,
                    fontSize = 9.sp,
                    fontWeight = if (selecionado)
                        FontWeight.Bold else FontWeight.Normal
                )
            }
        }

        Spacer(Modifier.weight(1f))

        Text(
            "V 0.2.0",
            color = Cinza,
            fontSize = 9.sp
        )
    }
}

@Composable
fun Cabecalho(tela: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(55.dp)
            .background(Fundo)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            tela,
            color = Branco,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.weight(1f))

        Text(
            "MEU",
            color = Branco,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )
        Text(
            "IPTV",
            color = Ciano,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 8.dp,
            bottom = 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(15.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Color(0xFF102D57),
                                Color(0xFF174E8D),
                                Color(0xFF321B67)
                            )
                        ),
                        RoundedCornerShape(20.dp)
                    )
                    .padding(22.dp)
            ) {
                Column(
                    modifier = Modifier.align(Alignment.CenterStart)
                ) {
                    Text(
                        "BEM-VINDO AO",
                        color = Ciano,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        "MEU IPTV",
                        color = Branco,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Black
                    )

                    Text(
                        "Seu entretenimento em um só lugar.",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 12.sp
                    )

                    Spacer(Modifier.height(13.dp))

                    Button(
                        onClick = { irPara("TV ao vivo") },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Azul
                        ),
                        contentPadding = PaddingValues(
                            horizontal = 18.dp,
                            vertical = 7.dp
                        )
                    ) {
                        Text("ASSISTIR AGORA", fontSize = 11.sp)
                    }
                }

                Text(
                    "▶",
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 35.dp),
                    color = Color.White.copy(alpha = 0.17f),
                    fontSize = 75.sp
                )
            }
        }

        item {
            TituloSecao("Continue assistindo", "Retome de onde parou")
            Spacer(Modifier.height(8.dp))

            val ultimo = canais.find { it.nome == ultimoCanal }

            CardDestaque(
                titulo = ultimo?.nome ?: "Sua programação",
                subtitulo = if (ultimo != null)
                    "Último canal assistido"
                else
                    "Explore os canais disponíveis",
                simbolo = "▶",
                clicar = {
                    if (ultimo != null) abrirCanal(ultimo)
                    else irPara("TV ao vivo")
                }
            )
        }

        item {
            TituloSecao("TV ao vivo", "Canais disponíveis")
            Spacer(Modifier.height(8.dp))

            if (carregando) {
                CircularProgressIndicator(color = Ciano)
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(canais.take(12)) { canal ->
                        CartaoCanal(
                            canal = canal,
                            favorito = false,
                            abrir = { abrirCanal(canal) },
                            favoritoClick = {}
                        )
                    }
                }
            }
        }

        item {
            TituloSecao("Categorias", "Explore por assunto")
            Spacer(Modifier.height(8.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                items(categorias) { categoria ->
                    Box(
                        modifier = Modifier
                            .width(125.dp)
                            .height(65.dp)
                            .background(
                                Brush.linearGradient(
                                    listOf(Cartao, Color(0xFF263E68))
                                ),
                                RoundedCornerShape(13.dp)
                            )
                            .clickable {
                                irPara("Categorias")
                            }
                            .padding(12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            categoria,
                            color = Branco,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            maxLines = 2
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TituloSecao(
    titulo: String,
    subtitulo: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                titulo,
                color = Branco,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                subtitulo,
                color = Cinza,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
fun CardDestaque(
    titulo: String,
    subtitulo: String,
    simbolo: String,
    clicar: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Cartao, RoundedCornerShape(14.dp))
            .clickable { clicar() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .background(
                    Brush.linearGradient(listOf(Azul, Roxo)),
                    RoundedCornerShape(12.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                simbolo,
                color = Branco,
                fontSize = 25.sp
            )
        }

        Spacer(Modifier.width(13.dp))

        Column(Modifier.weight(1f)) {
            Text(
                titulo,
                color = Branco,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
            Text(
                subtitulo,
                color = Cinza,
                fontSize = 10.sp
            )
        }

        Text(
            "ASSISTIR  ›",
            color = Ciano,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp
        )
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
            .width(145.dp)
            .background(Cartao, RoundedCornerShape(13.dp))
            .clickable { abrir() }
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF18365D), Color(0xFF34215F))
                    ),
                    RoundedCornerShape(10.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text("▶", color = Ciano, fontSize = 27.sp)
        }

        Spacer(Modifier.height(8.dp))

        Text(
            canal.nome,
            color = Branco,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            maxLines = 1
        )

        Text(
            canal.categoria,
            color = Cinza,
            fontSize = 9.sp,
            maxLines = 1
        )

        if (favorito) {
            Text(
                "♥",
                color = Roxo,
                modifier = Modifier.clickable { favoritoClick() }
            )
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
            .padding(horizontal = 18.dp)
    ) {
        TituloSecao(titulo, "${canais.size} canais")

        Spacer(Modifier.height(12.dp))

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
                Text(erro, color = Color.Red)
            }

            canais.isEmpty() -> {
                Text(
                    "Nenhum canal encontrado.",
                    color = Cinza
                )
            }

            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    contentPadding = PaddingValues(bottom = 20.dp)
                ) {
                    items(canais) { canal ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Cartao, RoundedCornerShape(11.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(
                                        Color(0xFF243B62),
                                        RoundedCornerShape(9.dp)
                                    )
                                    .clickable { abrirCanal(canal) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("▶", color = Ciano)
                            }

                            Spacer(Modifier.width(11.dp))

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { abrirCanal(canal) }
                            ) {
                                Text(
                                    canal.nome,
                                    color = Branco,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                                Text(
                                    canal.categoria,
                                    color = Cinza,
                                    fontSize = 10.sp
                                )
                            }

                            Text(
                                if (favoritos.contains(canal.endereco))
                                    "♥" else "♡",
                                color = Roxo,
                                fontSize = 22.sp,
                                modifier = Modifier
                                    .clickable {
                                        alternarFavorito(canal)
                                    }
                                    .padding(7.dp)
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
            .padding(18.dp)
    ) {
        TituloSecao("Categorias", "Escolha o que deseja assistir")

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                        Text(categoria, fontSize = 10.sp)
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF244C7E),
                        selectedLabelColor = Branco,
                        labelColor = Cinza
                    )
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (categoriaSelecionada.isNotBlank()) {
            Text(
                "Canais de $categoriaSelecionada",
                color = Branco,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(8.dp))
        }

        val lista = if (categoriaSelecionada.isBlank()) {
            canais
        } else {
            canais.filter {
                it.categoria == categoriaSelecionada
            }
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            items(lista) { canal ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Cartao, RoundedCornerShape(10.dp))
                        .clickable { abrirCanal(canal) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("▶", color = Ciano)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        canal.nome,
                        color = Branco,
                        fontSize = 12.sp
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
            .padding(18.dp)
    ) {
        OutlinedTextField(
            value = pesquisa,
            onValueChange = mudarPesquisa,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Pesquisar canal") },
            placeholder = { Text("Digite o nome...") },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Branco,
                unfocusedTextColor = Branco,
                focusedBorderColor = Ciano,
                unfocusedBorderColor = Cinza,
                focusedLabelColor = Ciano
            )
        )

        Spacer(Modifier.height(12.dp))

        TelaCanais(
            canais = canais,
            favoritos = favoritos,
            carregando = carregando,
            erro = "",
            abrirCanal = abrirCanal,
            alternarFavorito = alternarFavorito,
            titulo = "Resultados da busca"
        )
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
            .padding(16.dp)
    ) {
        Text(
            canal?.nome ?: "Player",
            color = Branco,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(10.dp))

        AndroidView(
            factory = { contexto ->
                PlayerView(contexto).apply {
                    this.player = player
                    useController = true
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.Black)
        )

        Spacer(Modifier.height(10.dp))

        Button(
            onClick = voltar,
            colors = ButtonDefaults.buttonColors(
                containerColor = Azul
            )
        ) {
            Text("Voltar aos canais")
        }
    }
}

@Composable
fun TelaConfiguracoes() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
    ) {
        TituloSecao("Configurações", "Preferências do aplicativo")

        Spacer(Modifier.height(15.dp))

        CartaoInformacao("Aparência", "Tema escuro")
        CartaoInformacao("Aplicativo", "MeuIPTV")
        CartaoInformacao("Versão", "0.2.0")
    }
}

@Composable
fun TelaSobre() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "MEU IPTV",
            color = Ciano,
            fontSize = 30.sp,
            fontWeight = FontWeight.Black
        )

        Text(
            "Seu entretenimento em um só lugar.",
            color = Cinza,
            fontSize = 13.sp
        )

        Spacer(Modifier.height(12.dp))

        Text(
            "Aplicativo de reprodução de canais IPTV.",
            color = Branco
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
            .padding(bottom = 10.dp),
        colors = CardDefaults.cardColors(
            containerColor = Cartao
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(Modifier.padding(15.dp)) {
            Text(
                titulo,
                color = Ciano,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(5.dp))
            Text(descricao, color = Branco)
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

