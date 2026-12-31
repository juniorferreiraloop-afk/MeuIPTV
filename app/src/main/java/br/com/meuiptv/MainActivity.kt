
package br.com.meuiptv

import android.content.Context
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.draw.scale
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
import kotlinx.coroutines.launch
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

private const val LISTA_PADRAO =
    "https://iptv-org.github.io/iptv/index.m3u"

data class Canal(
    val nome: String,
    val endereco: String,
    val categoria: String
)

data class MinhaLista(
    val id: String,
    val nome: String,
    val url: String = "",
    val conteudo: String = ""
)

fun codificar(valor: String): String =
    Base64.encodeToString(
        valor.toByteArray(Charsets.UTF_8),
        Base64.NO_WRAP
    )

fun decodificar(valor: String): String =
    try {
        String(
            Base64.decode(valor, Base64.NO_WRAP),
            Charsets.UTF_8
        )
    } catch (e: Exception) {
        ""
    }

fun salvarListas(
    contexto: Context,
    listas: List<MinhaLista>,
    ativa: String
) {
    val texto = listas.joinToString("\n") {
        listOf(
            it.id,
            codificar(it.nome),
            codificar(it.url),
            codificar(it.conteudo)
        ).joinToString("|")
    }

    contexto.getSharedPreferences(
        "meuiptv",
        Context.MODE_PRIVATE
    ).edit()
        .putString("minhas_listas", texto)
        .putString("lista_ativa", ativa)
        .apply()
}

fun carregarListas(contexto: Context): List<MinhaLista> {
    val preferencias = contexto.getSharedPreferences(
        "meuiptv",
        Context.MODE_PRIVATE
    )

    val texto = preferencias.getString("minhas_listas", "") ?: ""

    if (texto.isBlank()) {
        return listOf(
            MinhaLista(
                id = "padrao",
                nome = "Lista pública",
                url = LISTA_PADRAO
            )
        )
    }

    return texto.lines().mapNotNull { linha ->
        try {
            val partes = linha.split("|")
            if (partes.size < 4) return@mapNotNull null

            MinhaLista(
                id = partes[0],
                nome = decodificar(partes[1]),
                url = decodificar(partes[2]),
                conteudo = decodificar(partes[3])
            )
        } catch (e: Exception) {
            null
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestedOrientation =
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE

        setContent {
            MeuIPTV()
        }
    }
}

@Composable
fun MeuIPTV() {
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()

    val preferencias = remember {
        contexto.getSharedPreferences("meuiptv", Context.MODE_PRIVATE)
    }

    var tela by remember { mutableStateOf("Início") }
    var pesquisa by remember { mutableStateOf("") }
    var categoriaSelecionada by remember { mutableStateOf("") }
    var canalAtual by remember { mutableStateOf<Canal?>(null) }

    var listas by remember {
        mutableStateOf(carregarListas(contexto))
    }

    var listaAtivaId by remember {
        mutableStateOf(
            preferencias.getString("lista_ativa", "padrao") ?: "padrao"
        )
    }

    var canais by remember { mutableStateOf(listOf<Canal>()) }
    var carregando by remember { mutableStateOf(true) }
    var erro by remember { mutableStateOf("") }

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

    var urlNova by remember { mutableStateOf("") }
    var nomeNova by remember { mutableStateOf("") }

    val listaAtiva = listas.find { it.id == listaAtivaId }
        ?: listas.firstOrNull()

    val player = remember {
        ExoPlayer.Builder(contexto).build()
    }

    DisposableEffect(Unit) {
        onDispose {
            player.release()
        }
    }

    fun atualizarListas(novas: List<MinhaLista>, ativa: String) {
        listas = novas
        listaAtivaId = ativa
        salvarListas(contexto, novas, ativa)
    }

    fun adicionarListaUrl() {
        val endereco = urlNova.trim()
        if (endereco.isBlank()) return

        val nova = MinhaLista(
            id = System.currentTimeMillis().toString(),
            nome = nomeNova.trim().ifBlank {
                "Minha lista ${listas.size + 1}"
            },
            url = endereco
        )

        atualizarListas(listas + nova, nova.id)
        urlNova = ""
        nomeNova = ""
        tela = "TV ao vivo"
    }

    fun importarArquivo(uri: Uri) {
        escopo.launch {
            try {
                val conteudo = withContext(Dispatchers.IO) {
                    contexto.contentResolver.openInputStream(uri)
                        ?.bufferedReader()
                        ?.use { it.readText() }
                        ?: ""
                }

                if (!conteudo.contains("#EXTM3U")) {
                    erro = "O arquivo não parece ser uma lista M3U válida."
                    return@launch
                }

                val nomeArquivo = uri.lastPathSegment
                    ?.substringAfterLast("/")
                    ?.substringAfterLast(":")
                    ?.substringBeforeLast(".")
                    ?.ifBlank { "Lista importada" }
                    ?: "Lista importada"

                val nova = MinhaLista(
                    id = System.currentTimeMillis().toString(),
                    nome = nomeArquivo,
                    conteudo = conteudo
                )

                atualizarListas(listas + nova, nova.id)
                erro = ""
                tela = "TV ao vivo"
            } catch (e: Exception) {
                erro = "Não foi possível importar esse arquivo."
            }
        }
    }

    val seletorArquivo = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) importarArquivo(uri)
    }

    LaunchedEffect(
        listaAtiva?.id,
        listaAtiva?.url,
        listaAtiva?.conteudo
    ) {
        carregando = true
        erro = ""
        canais = emptyList()

        try {
            val texto = withContext(Dispatchers.IO) {
                if (!listaAtiva?.conteudo.isNullOrBlank()) {
                    listaAtiva!!.conteudo
                } else {
                    val endereco = listaAtiva?.url
                        ?: throw Exception("Lista não encontrada")

                    URL(endereco).openConnection().apply {
                        connectTimeout = 15000
                        readTimeout = 30000
                    }.getInputStream().bufferedReader().use {
                        it.readText()
                    }
                }
            }

            canais = lerPlaylist(texto)

            if (canais.isEmpty()) {
                erro = "Nenhum canal encontrado nessa lista."
            }
        } catch (e: Exception) {
            erro = "Erro ao carregar a lista. Verifique o endereço ou a internet."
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
            Modifier
                .fillMaxSize()
                .background(Fundo)
        ) {
            MenuLateral(tela) { tela = it }

            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Cabecalho(tela)

                Crossfade(
                    targetState = tela,
                    animationSpec = tween(280),
                    label = "transicaoTelas"
                ) { telaAtual ->
                    when (telaAtual) {
                        "Início" -> TelaInicio(
                            canais,
                            ultimoCanal,
                            carregando,
                            { abrirCanal(it) },
                            { tela = it }
                        )

                        "TV ao vivo" -> TelaCanais(
                            canais,
                            favoritos,
                            carregando,
                            erro,
                            { abrirCanal(it) },
                            { alternarFavorito(it) }
                        )

                        "Categorias" -> TelaCategorias(
                            canais,
                            categoriaSelecionada,
                            { categoriaSelecionada = it },
                            { abrirCanal(it) }
                        )

                        "Favoritos" -> TelaCanais(
                            canais.filter {
                                favoritos.contains(it.endereco)
                            },
                            favoritos,
                            carregando,
                            "",
                            { abrirCanal(it) },
                            { alternarFavorito(it) },
                            "Meus favoritos"
                        )

                        "Buscar" -> TelaBusca(
                            pesquisa,
                            { pesquisa = it },
                            canais.filter {
                                it.nome.contains(pesquisa, true)
                            },
                            favoritos,
                            carregando,
                            { abrirCanal(it) },
                            { alternarFavorito(it) }
                        )

                        "Player" -> TelaPlayer(
                            canalAtual,
                            player
                        ) {
                            tela = "TV ao vivo"
                        }

                        "Minhas listas" -> TelaMinhasListas(
                            listas = listas,
                            listaAtivaId = listaAtivaId,
                            urlNova = urlNova,
                            mudarUrl = { urlNova = it },
                            nomeNova = nomeNova,
                            mudarNome = { nomeNova = it },
                            adicionarUrl = { adicionarListaUrl() },
                            importar = {
                                seletorArquivo.launch(
                                    arrayOf(
                                        "application/x-mpegURL",
                                        "audio/x-mpegurl",
                                        "application/octet-stream",
                                        "text/plain",
                                        "*/*"
                                    )
                                )
                            },
                            selecionar = { id ->
                                atualizarListas(listas, id)
                                tela = "TV ao vivo"
                            },
                            excluir = { id ->
                                val novas = listas.filter { it.id != id }

                                if (novas.isEmpty()) {
                                    val padrao = MinhaLista(
                                        id = "padrao",
                                        nome = "Lista pública",
                                        url = LISTA_PADRAO
                                    )
                                    atualizarListas(listOf(padrao), padrao.id)
                                } else {
                                    val novaAtiva =
                                        if (id == listaAtivaId) novas.first().id
                                        else listaAtivaId

                                    atualizarListas(novas, novaAtiva)
                                }
                            },
                            erro = erro
                        )

                        "Configurações" -> TelaConfiguracoes()
                        "Sobre" -> TelaSobre()
                    }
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
        "Minhas listas" to "▤",
        "Categorias" to "▦",
        "Favoritos" to "♥",
        "Buscar" to "⌕",
        "Configurações" to "⚙",
        "Sobre" to "ⓘ"
    )

    Column(
        Modifier
            .width(76.dp)
            .fillMaxHeight()
            .background(Painel)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("MEU", color = Branco, fontSize = 14.sp, fontWeight = FontWeight.Black)
        Text("IPTV", color = Ciano, fontSize = 14.sp, fontWeight = FontWeight.Black)

        Spacer(Modifier.height(9.dp))

        opcoes.forEach { opcao ->
            val selecionado = tela == opcao.first
            val escala by animateFloatAsState(
                targetValue = if (selecionado) 1.07f else 1f,
                animationSpec = spring(stiffness = 350f),
                label = "menuEscala"
            )

            Column(
                Modifier
                    .fillMaxWidth()
                    .scale(escala)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
                    .background(
                        if (selecionado) Color(0xFF203B65)
                        else Color.Transparent,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { selecionar(opcao.first) }
                    .padding(vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    opcao.second,
                    color = if (selecionado) Ciano else Cinza,
                    fontSize = 17.sp
                )
                Text(
                    opcao.first,
                    color = if (selecionado) Branco else Cinza,
                    fontSize = 7.sp,
                    maxLines = 1
                )
            }
        }

        Spacer(Modifier.weight(1f))
        Text("0.5.0", color = Cinza, fontSize = 8.sp)
    }
}

@Composable
fun Cabecalho(tela: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(tela, color = Branco, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        Text("MEU", color = Branco, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text("IPTV", color = Ciano, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun TelaMinhasListas(
    listas: List<MinhaLista>,
    listaAtivaId: String,
    urlNova: String,
    mudarUrl: (String) -> Unit,
    nomeNova: String,
    mudarNome: (String) -> Unit,
    adicionarUrl: () -> Unit,
    importar: () -> Unit,
    selecionar: (String) -> Unit,
    excluir: (String) -> Unit,
    erro: String
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 13.dp, vertical = 5.dp)
    ) {
        Text("MINHAS LISTAS", color = Branco, fontSize = 14.sp, fontWeight = FontWeight.Bold)

        Spacer(Modifier.height(5.dp))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = importar,
                colors = ButtonDefaults.buttonColors(containerColor = Azul),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text("＋ IMPORTAR ARQUIVO", fontSize = 9.sp)
            }

            OutlinedButton(
                onClick = adicionarUrl,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text("ADICIONAR URL", fontSize = 9.sp)
            }
        }

        Spacer(Modifier.height(5.dp))

        OutlinedTextField(
            value = nomeNova,
            onValueChange = mudarNome,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Nome da lista (opcional)", fontSize = 10.sp) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Branco,
                unfocusedTextColor = Branco,
                focusedBorderColor = Ciano,
                unfocusedBorderColor = Cinza
            )
        )

        OutlinedTextField(
            value = urlNova,
            onValueChange = mudarUrl,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Endereço da lista M3U", fontSize = 10.sp) },
            placeholder = { Text("https://servidor/lista.m3u", fontSize = 10.sp) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Branco,
                unfocusedTextColor = Branco,
                focusedBorderColor = Ciano,
                unfocusedBorderColor = Cinza
            )
        )

        if (erro.isNotBlank()) {
            Text(erro, color = Color(0xFFFF7777), fontSize = 9.sp)
        }

        Spacer(Modifier.height(8.dp))

        Text("LISTAS SALVAS", color = Ciano, fontSize = 10.sp, fontWeight = FontWeight.Bold)

        Spacer(Modifier.height(5.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listas, key = { it.id }) { lista ->
                val ativa = lista.id == listaAtivaId

                Row(
                    Modifier
                        .fillMaxWidth()
                        .animateContentSize()
                        .background(
                            if (ativa) Color(0xFF203B65) else Cartao,
                            RoundedCornerShape(9.dp)
                        )
                        .padding(9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        Modifier.weight(1f).clickable { selecionar(lista.id) }
                    ) {
                        Text(lista.nome, color = Branco, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (lista.conteudo.isNotBlank()) "Arquivo importado" else lista.url,
                            color = Cinza,
                            fontSize = 8.sp,
                            maxLines = 1
                        )
                    }

                    if (ativa) {
                        Text("ATIVA", color = Ciano, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    } else {
                        TextButton(onClick = { selecionar(lista.id) }) {
                            Text("USAR", color = Ciano, fontSize = 9.sp)
                        }
                    }

                    TextButton(onClick = { excluir(lista.id) }) {
                        Text("EXCLUIR", color = Color(0xFFFF7777), fontSize = 8.sp)
                    }
                }
            }
        }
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
    val ultimo = canais.find { it.nome == ultimoCanal }
    val categorias = canais.map { it.categoria }.distinct().sorted().take(8)

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        AnimatedVisibility(
            visible = ultimo != null,
            enter = fadeIn() + slideInVertically { -it / 3 },
            exit = fadeOut()
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Cartao, RoundedCornerShape(8.dp))
                    .clickable { ultimo?.let { abrirCanal(it) } }
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("▶", color = Ciano)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Continuar: ${ultimo?.nome ?: ""}",
                    color = Branco,
                    fontSize = 10.sp,
                    modifier = Modifier.weight(1f)
                )
                Text("ASSISTIR", color = Ciano, fontSize = 9.sp)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("TV AO VIVO", color = Branco, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { irPara("TV ao vivo") }) {
                Text("VER TODOS ›", color = Ciano, fontSize = 9.sp)
            }
        }

        if (carregando) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Ciano)
            }
        } else {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(canais.take(20), key = { it.endereco }) { canal ->
                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn(tween(350)) +
                            slideInVertically(
                                initialOffsetY = { it / 4 },
                                animationSpec = tween(350)
                            )
                    ) {
                        CartaoCanal(canal, false, { abrirCanal(canal) }, {})
                    }
                }
            }
        }

        Text("CATEGORIAS", color = Branco, fontSize = 12.sp, fontWeight = FontWeight.Bold)

        LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            items(categorias) { categoria ->
                CartaoCategoria(categoria) {
                    irPara("Categorias")
                }
            }
        }
    }
}

@Composable
fun CartaoCategoria(
    categoria: String,
    clicar: () -> Unit
) {
    var selecionado by remember { mutableStateOf(false) }

    val cor by animateColorAsState(
        targetValue = if (selecionado) Azul else Cartao,
        animationSpec = tween(250),
        label = "corCategoria"
    )

    val escala by animateFloatAsState(
        targetValue = if (selecionado) 1.06f else 1f,
        animationSpec = spring(stiffness = 350f),
        label = "escalaCategoria"
    )

    Box(
        Modifier
            .width(105.dp)
            .height(36.dp)
            .scale(escala)
            .background(cor, RoundedCornerShape(8.dp))
            .clickable {
                selecionado = !selecionado
                clicar()
            }
            .padding(7.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(categoria, color = Branco, fontSize = 9.sp, maxLines = 1)
    }
}

@Composable
fun CartaoCanal(
    canal: Canal,
    favorito: Boolean,
    abrir: () -> Unit,
    favoritoClick: () -> Unit
) {
    var pressionado by remember { mutableStateOf(false) }

    val escala by animateFloatAsState(
        targetValue = if (pressionado) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = 0.55f,
            stiffness = 400f
        ),
        label = "escalaCartao"
    )

    Column(
        Modifier
            .width(145.dp)
            .scale(escala)
            .background(Cartao, RoundedCornerShape(12.dp))
            .clickable {
                pressionado = true
                abrir()
            }
            .padding(8.dp)
            .animateContentSize()
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(55.dp)
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(0xFF087BFF),
                            Color(0xFF702BDB),
                            Color(0xFF00CFFF)
                        )
                    ),
                    RoundedCornerShape(9.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text("▶", color = Branco, fontSize = 25.sp)
        }

        Spacer(Modifier.height(7.dp))

        Text(
            canal.nome,
            color = Branco,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )

        Text(canal.categoria, color = Cinza, fontSize = 8.sp, maxLines = 1)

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
        Modifier.fillMaxSize().padding(horizontal = 12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(titulo, color = Branco, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text("${canais.size} canais", color = Cinza, fontSize = 9.sp)
        }

        when {
            carregando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Ciano)
            }

            erro.isNotBlank() -> Text(erro, color = Color.Red, fontSize = 10.sp)

            canais.isEmpty() -> Text("Nenhum canal encontrado.", color = Cinza)

            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(canais, key = { it.endereco }) { canal ->
                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn(tween(250)) +
                            slideInVertically { it / 5 }
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(Cartao, RoundedCornerShape(8.dp))
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("▶", color = Ciano, modifier = Modifier.clickable { abrirCanal(canal) })
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f).clickable { abrirCanal(canal) }) {
                                Text(canal.nome, color = Branco, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text(canal.categoria, color = Cinza, fontSize = 8.sp)
                            }
                            Text(
                                if (favoritos.contains(canal.endereco)) "♥" else "♡",
                                color = Roxo,
                                fontSize = 18.sp,
                                modifier = Modifier.clickable { alternarFavorito(canal) }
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
    val categorias = canais.map { it.categoria }.distinct().sorted()

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Text("CATEGORIAS", color = Branco, fontSize = 13.sp, fontWeight = FontWeight.Bold)

        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            categorias.forEach { categoria ->
                FilterChip(
                    selected = categoriaSelecionada == categoria,
                    onClick = {
                        selecionarCategoria(
                            if (categoriaSelecionada == categoria) "" else categoria
                        )
                    },
                    label = { Text(categoria, fontSize = 9.sp) }
                )
            }
        }

        val lista = if (categoriaSelecionada.isBlank()) canais
        else canais.filter { it.categoria == categoriaSelecionada }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            items(lista, key = { it.endereco }) { canal ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Cartao, RoundedCornerShape(8.dp))
                        .clickable { abrirCanal(canal) }
                        .padding(9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("▶", color = Ciano)
                    Spacer(Modifier.width(8.dp))
                    Text(canal.nome, color = Branco, fontSize = 10.sp)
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
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        OutlinedTextField(
            value = pesquisa,
            onValueChange = mudarPesquisa,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Pesquisar canal") },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Branco,
                unfocusedTextColor = Branco,
                focusedBorderColor = Ciano,
                unfocusedBorderColor = Cinza
            )
        )

        TelaCanais(
            canais,
            favoritos,
            carregando,
            "",
            abrirCanal,
            alternarFavorito,
            "Resultados"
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
        Modifier
            .fillMaxSize()
            .background(Fundo)
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().height(32.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                canal?.nome ?: "Player",
                color = Branco,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1
            )

            TextButton(onClick = voltar) {
                Text("VOLTAR", color = Ciano, fontSize = 10.sp)
            }
        }

        AndroidView(
            factory = { contexto ->
                PlayerView(contexto).apply {
                    this.player = player
                    useController = true
                    controllerShowTimeoutMs = 2500
                    controllerHideOnTouch = true
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    keepScreenOn = true
                }
            },
            update = { it.player = player },
            modifier = Modifier.fillMaxWidth().weight(1f).background(Color.Black)
        )

        Row(
            Modifier.fillMaxWidth().height(23.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("● REPRODUZINDO", color = Cinza, fontSize = 8.sp)
            Spacer(Modifier.weight(1f))
            Text("MEU IPTV", color = Ciano, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun TelaConfiguracoes() {
    Column(Modifier.fillMaxSize().padding(15.dp)) {
        TituloSecao("Configurações", "Preferências do aplicativo")
        Spacer(Modifier.height(10.dp))
        CartaoInformacao("Aparência", "Tema escuro")
        CartaoInformacao("Aplicativo", "MeuIPTV")
        CartaoInformacao("Versão", "0.5.0")
    }
}

@Composable
fun TelaSobre() {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("MEU IPTV", color = Ciano, fontSize = 25.sp, fontWeight = FontWeight.Black)
        Text("Seu entretenimento em um só lugar.", color = Cinza, fontSize = 11.sp)
        Text("Aplicativo de reprodução de canais IPTV.", color = Branco, fontSize = 10.sp)
    }
}

@Composable
fun TituloSecao(titulo: String, subtitulo: String) {
    Column {
        Text(titulo, color = Branco, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(subtitulo, color = Cinza, fontSize = 9.sp)
    }
}

@Composable
fun CartaoInformacao(titulo: String, descricao: String) {
    Card(
        Modifier.fillMaxWidth().padding(bottom = 7.dp),
        colors = CardDefaults.cardColors(containerColor = Cartao)
    ) {
        Column(Modifier.padding(11.dp)) {
            Text(titulo, color = Ciano, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            Text(descricao, color = Branco, fontSize = 10.sp)
        }
    }
}

fun lerPlaylist(texto: String): List<Canal> {
    val resultado = mutableListOf<Canal>()
    var nome = ""
    var categoria = "Outros"

    for (linhaOriginal in texto.lines()) {
        val linha = linhaOriginal.trim()

        if (linha.startsWith("#EXTINF", ignoreCase = true)) {
            nome = linha.substringAfterLast(",").trim()

            val grupo = Regex("""group-title="([^"]+)"""")
                .find(linha)

            categoria = grupo?.groupValues?.get(1) ?: "Outros"

            if (nome.isBlank()) nome = "Canal"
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
