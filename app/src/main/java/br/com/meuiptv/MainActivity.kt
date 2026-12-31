
pacote br.com.meuiptv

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

valor privado Fundo = Cor(0xFF070B16)
val privado Painel = Cor(0xFF10182A)
valor privado Cartao = Cor(0xFF17233A)
valor privado Azul = Cor(0xFF168BFF)
val privado Ciano = Cor (0xFF00D9FF)
valor privado Roxo = Cor(0xFF873DFF)
valor privado Branco = Cor(0xFFF5F7FF)
valor privado Cinza = Cor(0xFF9BA9C0)

valor const privado LISTA_PADRAO =
    "https://iptv-org.github.io/iptv/index.m3u"

classe de dados Canal(
    val nome: String,
    val endereco: String,
    Val categoria: String
)

classe de dados MinhaLista(
    ID válido: String,
    val nome: String,
    val url: String = "",
    val conteudo: String = ""
)

fun codificar(valor: String): String =
    Base64.encodeToString(
        valor.toByteArray(Charsets.UTF_8),
        Base64.NO_WRAP
    )

funmhar(valor: String): String =
    tente {
        String(
            Base64.decode(valor, Base64.NO_WRAP),
            Charsets.UTF_8
        )
    } catch (e: Exception) {
        ""
    }

diversão salvarListas(
    contexto: Contexto,
    listas: Lista<MinhaLista>,
    ativa: String
) {
    val texto = listas.joinToString("\n") {
        listaDe(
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

fun CarregarListas(contexto: Context): List<MinhaLista> {
    val preferências = contexto.getSharedPreferences(
        "meuiptv",
        Context.MODE_PRIVATE
    )

    val texto = preferências.getString("minhas_listas", "") ?: ""

    if (texto.isBlank()) {
        retornar listaDe(
            MinhaLista(
                id = "padrao",
                nome = "Lista pública",
                url = LISTA_PADRAO
            )
        )
    }

    return texto.lines().mapNotNull { linha ->
        tente {
            val partes = linha.split("|")
            se (partes.size < 4) retorne @mapNotNull null

            MinhaLista(
                id = partes[0],
                nome = decodificar(partes[1]),
                url = decodificar(partes[2]),
                conteudo = decodificar(partes[3])
            )
        } catch (e: Exception) {
            nulo
        }
    }
}

classe MainActivity : ComponentActivity() {
    sobrescrever fun onCreate(savedInstanceState: Bundle?) {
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
    val contexto = LocalContext.atual
    val escopo = lembrarCoroutineScope()

    val preferências = lembre-se {
        contexto.getSharedPreferences("meuiptv", Context.MODE_PRIVATE)
    }

    var tela by Remember { mutableStateOf("Início") }
    var pesquisa por lembre-se { mutableStateOf("") }
    var categorizSelecionada by remember { mutableStateOf("") }
    var canalAtual por remember { mutableStateOf<Canal?>(null) }

    var listas por remember {
        mutableStateOf(carregarListas(contexto))
    }

    var listaAtivaId por lembrar {
        mutableStateOf(
            preferências.getString("lista_ativa", "padrão") ?: "padrão"
        )
    }

    var canais por remember { mutableStateOf(listOf<Canal>()) }
    var carregando por lembre-se { mutableStateOf(true) }
    var erro por remember { mutableStateOf("") }

    var favoritos por remember {
        mutableStateOf(
            preferências.getStringSet("favoritos", emptySet())
                ?.toSet() ?: emptySet()
        )
    }

    var ultimoCanal por remember {
        mutableStateOf(
            preferências.getString("ultimo_canal", "") ?: ""
        )
    }

    var urlNova por remember { mutableStateOf("") }
    var nomeNova por remember { mutableStateOf("") }

    val listaAtiva = listas.find { it.id == listaAtivaId }
        ?: listas.firstOrNull()

    val player = lembre-se {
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

    divertido importarArquivo(uri: Uri) {
        .lançar {
            tente {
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
                    conteúdo = conteúdo
                )

                atualizarListas(listas + nova, nova.id)
                erro = ""
                tela = "TV ao vivo"
            } catch (e: Exception) {
                erro = "Não foi possível importar esse arquivo."
            }
        }
    }

    val selecionarArquivo = rememberLauncherForActivityResult(
        contrato = ActivityResultContracts.OpenDocument()
    ) { uri ->
        se (uri != null) importarArquivo(uri)
    }

    Efeito de lançamento(
        listaAtiva?.id,
        listaAtiva?.url,
        listaAtiva?.conteudo
    ) {
        carregando = true
        erro = ""
        canais = emptyList()

        tente {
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

        Carregando = false
    }

    fun abrirCanal(canal: Canal) {
        canalAtual = canal
        ultimoCanal = canal.nome

        preferências.edit()
            .putString("ultimo_canal", canal.nome)
            .apply()

        tela = "Jogador"
    }

    fun alternarFavorito(canal: Canal) {
        val novos = favoritos.toMutableSet()

        if (novos.contains(canal.endereco)) {
            novos.remove(canal.endereco)
        } else {
            novos.add(canal.endereco)
        }

        favoritos = novos

        preferências.edit()
            .putStringSet("favoritos", novos)
            .apply()
    }

    LaunchedEffect(tela, canalAtual) {
        se (tela == "Player" && canalAtual != null) {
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
        Linha(
            Modificador
                .fillMaxSize()
                .background(Fundo)
        ) {
            MenuLateral(tela) { tela = it }

            Coluna(
                Modificador
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Cabecão(tela)

                Crossfade(
                    targetState = tela,
                    animationSpec = tween(280),
                    rótulo = "transicaoTelas"
                ) { telaAtual ->
                    quando (telaAtual) {
                        "Início" -> TelaInicio(
                            canais,
                            ultimoCanal,
                            carregando,
                            { abrirCanal(it) },
                            { tela = isso }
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

                        "Buscar" -> TelaBuscar(
                            pesquisa,
                            { pesquisa = isso },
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
                            jogador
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
                                SelecionarArquivo.launch(
                                    arrayOf(
                                        "application/x-mpegURL",
                                        "audio/x-mpegurl",
                                        "application/octet-stream",
                                        "texto/simples",
                                        "*/*"
                                    )
                                )
                            },
                            pe = { id ->
                                atualizarListas(listas, id)
                                tela = "TV ao vivo"
                            },
                            bem = { id ->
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
                                        se (id == listaAtivaId) novas.primeiro().id
                                        senão listaAtivaId

                                    atualizarListas(novas, novaAtiva)
                                }
                            },
                            erro = erro
                        )

                        "Configurações" -> TelaConfigurações()
                        "Sobre" -> TelaSobre()
                    }
                }
            }
        }
    }
}

@Composable
MenuLateral(
    tela: String,
    —: (String) -> Unidade
) {
    val opcoes = listaDe(
        "Início" para "⌂",
        "TV ao vivo" para "▣",
        "Minhas listas" para "▤",
        "Categorias" para "▦",
        "Favoritos" para "♥",
        "Buscar" para "⌕",
        "Configurações" para "⚙",
        "Sobre" para "ⓘ"
    )

    Coluna(
        Modificador
            .width(76.dp)
            .fillMaxHeight()
            .background(Painel)
            .padding(vertical = 6.dp),
        AlinhamentoHorizontal = Alinhamento.CentralizarHorizontalmente
    ) {
        Texto("MEU", cor = Branco, tamanhoDaFonte = 14.sp, pesoDaFonte = PesoDaFonte.Preto)
        Texto("IPTV", cor = Ciano, tamanhoDaFonte = 14.sp, pesoDaFonte = PesoDaFonte.Preto)

        Spacer(Modifier.height(9.dp))

        opcoes.forEach { opcao ->
            val selecionado = tela == opcao.first
            val escala por animateFloatAsState(
                targetValue = if (selecionado) 1.07f else 1f,
                animationSpec = spring(stiffness = 350f),
                rótulo = "menuEscala"
            )

            Coluna(
                Modificador
                    .fillMaxWidth()
                    .scale(escala)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
                    .background(
                        if (selecionado) Color(0xFF203B65)
                        Caso contrário, Color.Transparent,
                        RoundedCornerShape(8.dp)
                    )
                    .clicável { selecionar(opcao.first) }
                    .padding(vertical = 5.dp),
                AlinhamentoHorizontal = Alinhamento.CentralizarHorizontalmente
            ) {
                Texto(
                    opcao.second,
                    color = if (selecionado) Ciano else Cinza,
                    tamanho da fonte = 17.sp
                )
                Texto(
                    opcao.first,
                    color = if (selecionado) Branco else Cinza,
                    fontSize = 7.sp,
                    maxLines = 1
                )
            }
        }

        Spacer(Modifier.weight(1f))
        Texto("0.5.0", cor = Cinza, tamanho da fonte = 8.sp)
    }
}

@Composable
fun Cabecalho(tela: String) {
    Linha(
        Modificador
            .fillMaxWidth()
            .height(40.dp)
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVerticalmente
    ) {
        Texto(tela, cor = Branco, tamanhoDaFonte = 15.sp, pesoDaFonte = PesoDaFonte.Negrito)
        Spacer(Modifier.weight(1f))
        Texto("MEU", cor = Branco, tamanhoDaFonte = 11.sp, pesoDaFonte = PesoDaFonte.Negrito)
        Texto("IPTV", cor = Ciano, tamanhoDaFonte = 11.sp, pesoDaFonte = PesoDaFonte.Negrito)
    }
}

@Composable
divertido TelaMinhasListas(
    listas: Lista<MinhaLista>,
    listaAtivaId: String,
    urlNova: String,
    mudarUrl: (String) -> Unidade,
    nomeNova: String,
    mudarNome: (String) -> Unit,
    adicionarUrl: () -> Unidade,
    : () -> Unidade,
    : (String) -> Unidade,
    : (String) -> Unidade,
    erro: String
) {
    Coluna(
        Modificador
            .fillMaxSize()
            .padding(horizontal = 13.dp, vertical = 5.dp)
    ) {
        Text("MINHAS LISTAS", color = Branco, fontSize = 14.sp, fontWeight = FontWeight.Bold)

        Spacer(Modifier.height(5.dp))

        Linha(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Botão(
                onClick = importar,
                cores = ButtonDefaults.buttonColors(containerColor = Azul),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text("＋ IMPORTAR ARQUIVO", fontSize = 9.sp)
            }

            BotãoContornado(
                onClick = adicionarUrl,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text("URL ADICIONAR", fontSize = 9.sp)
            }
        }

        Spacer(Modifier.height(5.dp))

        OutlinedTextField(
            valor = nomeNova,
            onValueChange = mudarNome,
            modificador = Modificador.preencherLarguraMáxima(),
            singleLine = true,
            label = { Text("Nome da lista (opcional)", fontSize = 10.sp) },
            cores = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Branco,
                unfocusedTextColor = Branco,
                focusedBorderColor = Ciano,
                unfocusedBorderColor = Cinza
            )
        )

        OutlinedTextField(
            valor = urlNova,
            onValueChange = mudarUrl,
            modificador = Modificador.preencherLarguraMáxima(),
            singleLine = true,
            label = { Text("Endereço da lista M3U", fontSize = 10.sp) },
            placeholder = { Text("https://servidor/lista.m3u", fontSize = 10.sp) },
            cores = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Branco,
                unfocusedTextColor = Branco,
                focusedBorderColor = Ciano,
                unfocusedBorderColor = Cinza
            )
        )

        if (erro.isNotBlank()) {
            Texto(erro, cor = Cor(0xFFFF7777), tamanhoDaFonte = 9.sp)
        }

        Spacer(Modifier.height(8.dp))

        Texto("LISTAS SALVAS", cor = Ciano, tamanho da fonte = 10.sp, peso da fonte = Peso da fonte.Negrito)

        Spacer(Modifier.height(5.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itens(listas, key = { it.id }) { lista ->
                val ativa = lista.id == listaAtivaId

                Linha(
                    Modificador
                        .fillMaxWidth()
                        .animateContentSize()
                        .background(
                            if (ativa) Color(0xFF203B65) else Cartao,
                            RoundedCornerShape(9.dp)
                        )
                        .padding(9.dp),
                    verticalAlignment = Alignment.CenterVerticalmente
                ) {
                    Coluna(
                        Modifier.weight(1f).clickable { selecionar(lista.id) }
                    ) {
                        Texto(lista.nome, cor = Branco, tamanhoDaFonte = 11.sp, pesoDaFonte = PesoDaFonte.Negrito)
                        Texto(
                            if (lista.conteudo.isNotBlank()) "Arquivo importado" else lista.url,
                            cor = Cinza,
                            fontSize = 8.sp,
                            maxLines = 1
                        )
                    }

                    if (ativa) {
                        Texto("ATIVA", cor = Ciano, tamanhoDaFonte = 9.sp, pesoDaFonte = PesoDaFonte.Negrito)
                    } else {
                        TextButton(onClick = { selecionar(lista.id) }) {
                            Texto("USAR", cor = Ciano, tamanho da fonte = 9.sp)
                        }
                    }

                    TextButton(onClick = { excluir(lista.id) }) {
                        Texto("EXCLUIR", cor = Cor(0xFFFF7777), tamanho da fonte = 8.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun TelaInicio(
    canais: Lista<Canal>,
    ultimoCanal: String,
    Carregando: Booleano,
    abrirCanal: (Canal) -> Unidade,
    irPara: (String) -> Unidade
) {
    val último = canais.find { it.nome == últimoCanal }
    val categorias = canais.map { it.categoria }.distinct().sorted().take(8)

    Coluna(
        Modificador
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Visibilidade Animada(
            visível = último != nulo,
            enter = fadeIn() + slideInVertically { -it / 3 },
            exit = fadeOut()
        ) {
            Linha(
                Modificador
                    .fillMaxWidth()
                    .background(Cartao, RoundedCornerShape(8.dp))
                    .clickable { último?.let { abrirCanal(it) } }
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVerticalmente
            ) {
                Texto("▶", cor = Ciano)
                Spacer(Modifier.width(8.dp))
                Texto(
                    "Continuar: ${ultimo?.nome ?: ""}",
                    cor = Branco,
                    fontSize = 10.sp,
                    modificador = Modificador.peso(1f)
                )
                Text("ASSISTIR", color = Ciano, fontSize = 9.sp)
            }
        }

        Linha(alinhamentoVertical = Alinhamento.CentralizarVerticalmente) {
            Texto("TV AO VIVO", cor = Branco, tamanho da fonte = 13.sp, peso da fonte = Peso da fonte.Negrito)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { irPara("TV ao vivo") }) {
                Texto("VER TODOS ›", cor = Ciano, tamanho da fonte = 9.sp)
            }
        }

        if (carregando) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                IndicadorDeProgressoCircular(cor = Ciano)
            }
        } else {
            LazyRow(
                modificador = Modificador.peso(1f),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                itens(canais.take(20), key = { it.endereco }) { canal ->
                    Visibilidade Animada(
                        visível = verdadeiro,
                        enter = fadeIn(tween(350)) +
                            deslizarVerticalmente(
                                initialOffsetY = { it / 4 },
                                animationSpec = tween(350)
                            )
                    ) {
                        CartaoCanal(canal, false, { abrirCanal(canal) }, {})
                    }
                }
            }
        }

        Texto("CATEGORIAS", cor = Branco, tamanhoDaFonte = 12.sp, pesoDaFonte = PesoDaFonte.Negrito)

        LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            itens(categorias) { categoria ->
                CartaoCategoria(categoria) {
                    irPara("Categorias")
                }
            }
        }
    }
}

@Composable
divertido CartaoCategoria(
    categoria: String,
    clicar: () -> Unidade
) {
    var selecionada por Remember { mutableStateOf(false) }

    val cor por animateColorAsState(
        targetValue = if (selecionado) Azul else Cartao,
        animationSpec = tween(250),
        rótulo = "corCategoria"
    )

    val escala por animateFloatAsState(
        targetValue = if (selecionado) 1.06f else 1f,
        animationSpec = spring(stiffness = 350f),
        rótulo = "escalaCategoria"
    )

    Caixa(
        Modificador
            .width(105.dp)
            .height(36.dp)
            .scale(escala)
            .background(cor, RoundedCornerShape(8.dp))
            .clicável {
                Selecionado = !selecionado
                clicar()
            }
            .padding(7.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Texto(categoria, cor = Branco, tamanhoDaFonte = 9.sp, linhasMáximas = 1)
    }
}

@Composable
divertido CartaoCanal(
    canal: Canal,
    favorito: Booleano,
    abrir: () -> Unidade,
    favoritoClick: () -> Unidade
) {
    var botões por lembrar { mutableStateOf(false) }

    val escala por animateFloatAsState(
        valorAlvo = se (pressionado) 0,94f senão 1f,
        animationSpec = spring(
            Taxa de amortecimento = 0,55f,
            rigidez = 400f
        ),
        rótulo = "escalaCartão"
    )

    Coluna(
        Modificador
            .width(145.dp)
            .scale(escala)
            .background(Cartao, RoundedCornerShape(12.dp))
            .clicável {
                = verdadeiro
                abrir()
            }
            .padding(8.dp)
            .animateContentSize()
    ) {
        Caixa(
            Modificador
                .fillMaxWidth()
                .height(55.dp)
                .background(
                    Brush.linearGradient(
                        listaDe(
                            Cor (0xFF087BFF),
                            Cor (0xFF702BDB),
                            Cor (0xFF00CFFF)
                        )
                    ),
                    RoundedCornerShape(9.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Texto("▶", cor = Branco, tamanho da fonte = 25.sp)
        }

        Spacer(Modifier.height(7.dp))

        Texto(
            canal.nome,
            cor = Branco,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )

        Texto(canal.categoria, cor = Cinza, tamanhoDaFonte = 8.sp, linhasMáximas = 1)

        if (favorito) {
            Texto(
                "♥",
                cor = Roxo,
                modificador = Modificador.clicável { favoritoClick() }
            )
        }
    }
}

@Composable
fun TelaCanais(
    canais: Lista<Canal>,
    favoritos: Set<String>,
    Carregando: Booleano,
    erro: String,
    abrirCanal: (Canal) -> Unidade,
    alternarFavorito: (Canal) -> Unidade,
    título: String = "Canais disponíveis"
) {
    Coluna(
        Modifier.fillMaxSize().padding(horizontal = 12.dp)
    ) {
        Linha(
            Modifier.fillMaxWidth().padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVerticalmente
        ) {
            Texto(título, cor = Branco, tamanhoDaFonte = 13.sp, pesoDaFonte = PesoDaFonte.Negrito)
            Spacer(Modifier.weight(1f))
            Text("${canais.size} canais", color = Cinza, fontSize = 9.sp)
        }

        quando {
            carregando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                IndicadorDeProgressoCircular(cor = Ciano)
            }

            erro.isNotBlank() -> Texto(erro, cor = Color.Red, tamanhoDaFonte = 10.sp)

            canais.isEmpty() -> Text("Nenhum canal encontrado.", color = Cinza)

            senão -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itens(canais, key = { it.endereco }) { canal ->
                    Visibilidade Animada(
                        visível = verdadeiro,
                        enter = fadeIn(tween(250)) +
                            deslizarVerticalmente { it / 5 }
                    ) {
                        Linha(
                            Modificador
                                .fillMaxWidth()
                                .background(Cartao, RoundedCornerShape(8.dp))
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVerticalmente
                        ) {
                            Texto("▶", cor = Ciano, modificador = Modificador.clicável { abrirCanal(canal) })
                            Spacer(Modifier.width(8.dp))
                            Coluna(Modificador.peso(1f).clicável { abrirCanal(canal) }) {
                                Texto(canal.nome, cor = Branco, tamanhoDaFonte = 10.sp, pesoDaFonte = PesoDaFonte.Negrito, linhasMáximas = 1)
                                Texto(canal.categoria, cor = Cinza, tamanho da fonte = 8.sp)
                            }
                            Texto(
                                if (favoritos.contains(canal.endereco)) "♥" else "♡",
                                cor = Roxo,
                                fontSize = 18.sp,
                                modificador = Modificador.clicável { alternarFavorito(canal) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
Tela divertidaCategorias(
    canais: Lista<Canal>,
    categoriaSelecionada: String,
    selecioneCategoria: (String) -> Unidade,
    abrirCanal: (Canal) -> Unidade
) {
    val categorias = canais.map { it.categoria }.distinct().sorted()

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Texto("CATEGORIAS", cor = Branco, tamanhoDaFonte = 13.sp, pesoDaFonte = PesoDaFonte.Negrito)

        Linha(
            Modificador.horizontalScroll(lembrarEstadoDeRolagem()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            categorias.forEach { categoria ->
                FilterChip(
                    selecionado = categoriaSelecionada == categoria,
                    onClick = {
                        Selecionar Categoria(
                            if (categoriaSelecionada == categoria) "" else categoria
                        )
                    },
                    rótulo = { Texto(categoria, tamanhoDaFonte = 9.sp) }
                )
            }
        }

        val lista = if (categoriaSelecionada.isBlank()) canais
        else canais.filter { it.categoria == categoriaSelecionada }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            itens(lista, key = { it.endereco }) { canal ->
                Linha(
                    Modificador
                        .fillMaxWidth()
                        .background(Cartao, RoundedCornerShape(8.dp))
                        .clickable { abrirCanal(canal) }
                        .padding(9.dp),
                    verticalAlignment = Alignment.CenterVerticalmente
                ) {
                    Texto("▶", cor = Ciano)
                    Spacer(Modifier.width(8.dp))
                    Texto(canal.nome, cor = Branco, tamanho da fonte = 10.sp)
                }
            }
        }
    }
}

@Composable
telaBusca(
    pesquisa: String,
    mudarPesquisa: (String) -> Unidade,
    canais: Lista<Canal>,
    favoritos: Set<String>,
    Carregando: Booleano,
    abrirCanal: (Canal) -> Unidade,
    alternarFavorito: (Canal) -> Unidade
) {
    Coluna(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        OutlinedTextField(
            valor = pesquisa,
            onValueChange = mudarPesquisa,
            modificador = Modificador.preencherLarguraMáxima(),
            singleLine = true,
            label = { Text("Pesquisar canal") },
            cores = OutlinedTextFieldDefaults.colors(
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
            AbrirCanal,
            AlternarFavorito,
            "Resultados"
        )
    }
}

@Composable
fun TelaPlayer(
    canal: Canal?,
    Player: ExoPlayer,
    voltar: () -> Unidade
) {
    Coluna(
        Modificador
            .fillMaxSize()
            .background(Fundo)
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Linha(
            Modifier.fillMaxWidth().height(32.dp),
            verticalAlignment = Alignment.CenterVerticalmente
        ) {
            Texto(
                canal?.nome ?: "Player",
                cor = Branco,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modificador = Modificador.peso(1f),
                maxLines = 1
            )

            TextButton(onClick = voltar) {
                Texto("VOLTAR", cor = Ciano, tamanho da fonte = 10.sp)
            }
        }

        AndroidView(
            fábrica = { contexto ->
                PlayerView(contexto).apply {
                    this.player = player
                    useController = true
                    controllerShowTimeoutMs = 2500
                    controllerHideOnTouch = true
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    keepScreenOn = true
                }
            },
            atualização = { it.player = player },
            modificador = Modifier.fillMaxWidth().weight(1f).background(Color.Black)
        )

        Linha(
            Modifier.fillMaxWidth().height(23.dp),
            verticalAlignment = Alignment.CenterVerticalmente
        ) {
            Text("● REPRODUZINDO", color = Cinza, fontSize = 8.sp)
            Spacer(Modifier.weight(1f))
            Texto("MEU IPTV", cor = Ciano, tamanhoDaFonte = 9.sp, pesoDaFonte = PesoDaFonte.Negrito)
        }
    }
}

@Composable
fun TelaConfigurações() {
    Column(Modifier.fillMaxSize().padding(15.dp)) {
        TituloSecao("Configurações", "Preferências do aplicativo")
        Spacer(Modifier.height(10.dp))
        CartaInformacao("Aparência", "Tema escuro")
        CartaoInformacao("Aplicativo", "MeuIPTV")
        CartaInformacao("Versão", "0.5.0")
    }
}

@Composable
fun TelaSobre() {
    Coluna(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        AlinhamentoHorizontal = Alinhamento.CentralizarHorizontalmente
    ) {
        Texto("MEU IPTV", cor = Ciano, tamanho da fonte = 25.sp, peso da fonte = Peso da fonte.Preto)
        Text("Seu entretenimento em um só lugar.", color = Cinza, fontSize = 11.sp)
        Text("Aplicativo de reprodução de canais IPTV.", color = Branco, fontSize = 10.sp)
    }
}

@Composable
divertido TituloSecao(título: String, subtitulo: String) {
    Coluna {
        Texto(título, cor = Branco, tamanhoDaFonte = 14.sp, pesoDaFonte = PesoDaFonte.Negrito)
        Texto(subtítulo, cor = Cinza, tamanho da fonte = 9.sp)
    }
}

@Composable
fun CartaoInformacao(título: String, descrição: String) {
    Cartão(
        Modifier.fillMaxWidth().padding(bottom = 7.dp),
        cores = CardDefaults.cardColors(containerColor = Cartao)
    ) {
        Coluna(Modificador.padding(11.dp)) {
            Texto(título, cor = Ciano, pesoDaFonte = PesoDaFonte.Negrito, tamanhoDaFonte = 11.sp)
            Text(descrição, color = Branco, fontSize = 10.sp)
        }
    }
}

fun lerPlaylist(texto: String): List<Canal> {
    val resultado = mutableListOf<Canal>()
    var nome = ""
    var categoria = "Outros"

    for (linhaOriginal em texto.lines()) {
        val linha = linhaOriginal.trim()

        if (linha.startsWith("#EXTINF", ignoreCase = true)) {
            nome = linha.substringAfterLast(",").trim()

            val grupo = Regex("""group-title="([^"]+)"""")
                .find(linha)

            categoria = grupo?.groupValues?.get(1) ?: "Outros"

            if (nome.isBlank()) nome = "Canal"
        } senão se (
            linha.isNotBlank() &&
            !linha.startsWith("#") &&
            nome.isNotBlank()
        ) {
            resultado.adicionar(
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

    retornar resultado
}