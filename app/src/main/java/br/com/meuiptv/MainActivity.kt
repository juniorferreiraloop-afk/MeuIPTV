
package br.com.meuiptv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

private val Fundo = Color(0xFF080D1B)
private val Cartao = Color(0xFF151E35)
private val Azul = Color(0xFF2589FF)
private val Roxo = Color(0xFF873DFF)
private val Branco = Color(0xFFF5F7FF)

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
        contexto.getSharedPreferences("meuiptv", android.content.Context.MODE_PRIVATE)
    }

    var favoritos by remember {
        mutableStateOf(
            preferencias.getStringSet("favoritos", emptySet()) ?: emptySet()
        )
    }

    var ultimoCanal by remember {
        mutableStateOf(preferencias.getString("ultimo_canal", "") ?: "")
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
                erro = "Nenhum canal foi encontrado."
            }
        } catch (e: Exception) {
            erro = "Não foi possível carregar os canais. Verifique sua internet."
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
            player.setMediaItem(MediaItem.fromUri(canalAtual!!.endereco))
            player.prepare()
            player.playWhenReady = true
        } else {
            player.pause()
        }
    }

    MaterialTheme {
        Scaffold(
            containerColor = Fundo,
            bottomBar = {
                NavigationBar(
                    containerColor = Color(0xFF10182B)
                ) {
                    val opcoes = listOf(
                        "Início", "TV ao vivo", "Categorias",
                        "Favoritos", "Buscar"
                    )

                    opcoes.forEach { nome ->
                        NavigationBarItem(
                            selected = tela == nome,
                            onClick = { tela = nome },
                            icon = {
                                Text(
                                    when (nome) {
                                        "Início" -> "⌂"
                                        "TV ao vivo" -> "▣"
                                        "Categorias" -> "▦"
                                        "Favoritos" -> "♡"
                                        else -> "⌕"
                                    },
                                    fontSize = 21.sp
                                )
                            },
                            label = {
                                Text(nome, fontSize = 10.sp)
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Azul,
                                selectedTextColor = Azul,
                                indicatorColor = Color(0xFF202F50),
                                unselectedIconColor = Color.LightGray,
                                unselectedTextColor = Color.LightGray
                            )
                        )
                    }
                }
            }
        ) { espaco ->

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(espaco)
                    .background(Fundo)
            ) {
                Cabecalho(tela)

                when (tela) {
                    "Início" -> {
                        TelaInicio(
                            ultimoCanal = ultimoCanal,
                            canais = canais,
                            carregando = carregando,
                            abrirCanal = { abrirCanal(it) },
                            irPara = { tela = it }
                        )
                    }

                    "TV ao vivo" -> {
                        TelaCanais(
                            canais = canais,
                            favoritos = favoritos,
                            carregando = carregando,
                            erro = erro,
                            abrirCanal = { abrirCanal(it) },
                            alternarFavorito = { alternarFavorito(it) }
                        )
                    }

                    "Player" -> {
                        TelaPlayer(
                            canal = canalAtual,
                            player = player,
                            voltar = { tela = "TV ao vivo" }
                        )
                    }

                    "Categorias" -> {
                        TelaCategorias(
                            canais = canais,
                            categoriaSelecionada = categoriaSelecionada,
                            selecionarCategoria = {
                                categoriaSelecionada = it
                            },
                            abrirCanal = { abrirCanal(it) }
                        )
                    }

                    "Favoritos" -> {
                        TelaCanais(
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
                    }

                    "Buscar" -> {
                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            OutlinedTextField(
                                value = pesquisa,
                                onValueChange = { pesquisa = it },
                                label = { Text("Nome do canal") },
                                placeholder = { Text("Digite para pesquisar...") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )

                            Spacer(Modifier.height(16.dp))

                            TelaCanais(
                                canais = canais.filter {
                                    it.nome.contains(
                                        pesquisa,
                                        ignoreCase = true
                                    )
                                },
                                favoritos = favoritos,
                                carregando = carregando,
                                erro = "",
                                abrirCanal = { abrirCanal(it) },
                                alternarFavorito = { alternarFavorito(it) }
                            )
                        }
                    }

                    "Configurações" -> {
                        TelaConfiguracoes()
                    }

                    "Sobre" -> {
                        TelaSobre()
                    }
                }
            }
        }
    }
}

@Composable
fun Cabecalho(tela: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF10182B))
            .padding(horizontal = 18.dp, vertical = 17.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("MEU", color = Branco, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("IPTV", color = Azul, fontSize = 22.sp, fontWeight = FontWeight.Bold)

        Spacer(Modifier.weight(1f))

        Text(
            tela,
            color = Color.LightGray,
            fontSize = 13.sp
        )
    }
}

@Composable
fun TelaInicio(
    ultimoCanal: String,
    canais: List<Canal>,
    carregando: Boolean,
    abrirCanal: (Canal) -> Unit,
    irPara: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp)
    ) {
        item {
            Text(
                "Bem-vindo ao MeuIPTV",
                color = Branco,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                "Seu entretenimento em um só lugar.",
                color = Color.LightGray,
                fontSize = 14.sp
            )
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Cartao),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        "▶  CONTINUE ASSISTINDO",
                        color = Azul,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(Modifier.height(12.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(145.dp)
                            .background(
                                Color(0xFF080D1B),
                                RoundedCornerShape(14.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("▶", color = Azul, fontSize = 48.sp)
                    }

                    Spacer(Modifier.height(12.dp))

                    Text(
                        if (ultimoCanal.isNotBlank()) ultimoCanal
                        else "Você ainda não assistiu a nenhum canal",
                        color = Branco,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(Modifier.height(10.dp))

                    Button(
                        onClick = {
                            val canal = canais.find {
                                it.nome == ultimoCanal
                            } ?: canais.firstOrNull()

                            if (canal != null) abrirCanal(canal)
                            else irPara("TV ao vivo")
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Azul
                        )
                    ) {
                        Text("Continuar assistindo")
                    }
                }
            }
        }

        item {
            Text(
                "Explore o MeuIPTV",
                color = Branco,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }

        item {
            LinhaAtalho("▣", "TV ao vivo", "Veja os canais disponíveis") {
                irPara("TV ao vivo")
            }
        }

        item {
            LinhaAtalho("▦", "Categorias", "Encontre canais por categoria") {
                irPara("Categorias")
            }
        }

        item {
            LinhaAtalho("♡", "Favoritos", "Seus canais preferidos") {
                irPara("Favoritos")
            }
        }

        item {
            LinhaAtalho("⚙", "Configurações", "Ajustes do aplicativo") {
                irPara("Configurações")
            }
        }

        item {
            LinhaAtalho("ⓘ", "Sobre", "Informações do MeuIPTV") {
                irPara("Sobre")
            }
        }
    }
}

@Composable
fun LinhaAtalho(
    simbolo: String,
    titulo: String,
    descricao: String,
    clicar: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { clicar() },
        colors = CardDefaults.cardColors(containerColor = Cartao),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(simbolo, color = Azul, fontSize = 28.sp)

            Spacer(Modifier.width(14.dp))

            Column {
                Text(titulo, color = Branco, fontWeight = FontWeight.Bold)
                Text(descricao, color = Color.LightGray, fontSize = 12.sp)
            }

            Spacer(Modifier.weight(1f))
            Text("›", color = Roxo, fontSize = 26.sp)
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
    Column(Modifier.fillMaxSize()) {
        Text(
            titulo,
            color = Branco,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(16.dp)
        )

        when {
            carregando -> {
                Box(
                    Modifier.fillMaxWidth().padding(30.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Azul)
                }
            }

            erro.isNotBlank() -> {
                Text(
                    erro,
                    color = Color.Red,
                    modifier = Modifier.padding(16.dp)
                )
            }

            canais.isEmpty() -> {
                Text(
                    "Nenhum canal encontrado.",
                    color = Color.LightGray,
                    modifier = Modifier.padding(16.dp)
                )
            }

            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(canais) { canal ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = Cartao
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { abrirCanal(canal) }
                                    .padding(13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .background(
                                            Color(0xFF24365A),
                                            RoundedCornerShape(10.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("▶", color = Azul)
                                }

                                Spacer(Modifier.width(12.dp))

                                Column(Modifier.weight(1f)) {
                                    Text(
                                        canal.nome,
                                        color = Branco,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        canal.categoria,
                                        color = Color.LightGray,
                                        fontSize = 11.sp
                                    )
                                }

                                Text(
                                    if (favoritos.contains(canal.endereco)) "♥"
                                    else "♡",
                                    color = Roxo,
                                    fontSize = 25.sp,
                                    modifier = Modifier.clickable {
                                        alternarFavorito(canal)
                                    }.padding(5.dp)
                                )
                            }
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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        item {
            Text(
                "Escolha uma categoria",
                color = Branco,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold
            )
        }

        items(categorias) { categoria ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        selecionarCategoria(
                            if (categoriaSelecionada == categoria) ""
                            else categoria
                        )
                    },
                colors = CardDefaults.cardColors(
                    containerColor = if (categoriaSelecionada == categoria)
                        Color(0xFF263D68) else Cartao
                )
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("▦", color = Azul, fontSize = 23.sp)
                    Spacer(Modifier.width(12.dp))
                    Text(categoria, color = Branco)
                    Spacer(Modifier.weight(1f))
                    Text("›", color = Roxo, fontSize = 24.sp)
                }
            }
        }

        if (categoriaSelecionada.isNotBlank()) {
            item {
                Text(
                    "Canais de $categoriaSelecionada",
                    color = Branco,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }

            items(canais.filter {
                it.categoria == categoriaSelecionada
            }) { canal ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { abrirCanal(canal) },
                    colors = CardDefaults.cardColors(containerColor = Cartao)
                ) {
                    Text(
                        "▶  ${canal.nome}",
                        color = Branco,
                        modifier = Modifier.padding(15.dp)
                    )
                }
            }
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
            .padding(16.dp)
    ) {
        Text(
            "Player de TV",
            color = Branco,
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(15.dp))

        AndroidView(
            factory = { contexto ->
                PlayerView(contexto).apply {
                    this.player = player
                    useController = true
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black)
        )

        Spacer(Modifier.height(18.dp))

        Text(
            canal?.nome ?: "Nenhum canal selecionado",
            color = Branco,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            "Reprodução de TV ao vivo",
            color = Color.LightGray
        )

        Spacer(Modifier.height(20.dp))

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
            .padding(18.dp)
    ) {
        Text(
            "Configurações",
            color = Branco,
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(18.dp))

        CartaoInformacao(
            "Aparência",
            "Tema escuro ativado"
        )

        CartaoInformacao(
            "Aplicativo",
            "MeuIPTV"
        )

        CartaoInformacao(
            "Versão",
            "0.2.0"
        )
    }
}

@Composable
fun TelaSobre() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(35.dp))

        Text(
            "MEU",
            color = Branco,
            fontSize = 35.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            "IPTV",
            color = Azul,
            fontSize = 35.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(20.dp))

        Text(
            "Seu entretenimento em um só lugar.",
            color = Color.LightGray
        )

        Spacer(Modifier.height(25.dp))

        Text(
            "MeuIPTV",
            color = Branco,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            "Aplicativo de reprodução de canais IPTV.",
            color = Color.LightGray
        )
    }
}

@Composable
fun CartaoInformacao(titulo: String, descricao: String) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        colors = CardDefaults.cardColors(containerColor = Cartao)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(titulo, color = Azul, fontWeight = FontWeight.Bold)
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
