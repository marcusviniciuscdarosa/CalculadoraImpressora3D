package com.calc3d.app.util

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

data class MwCollectionItem(val modelId: Long, val title: String, val cover: String) {
    val url: String get() = "https://makerworld.com/models/$modelId"
}

data class MwCollection(val title: String, val total: Int, val items: List<MwCollectionItem>)

fun isMakerWorldCollection(url: String) = isMakerWorld(url) && Regex("/collections/\\d+").containsMatchIn(url)

/** id do modelo a partir de um link do MakerWorld (".../models/1900727-bismarck..."). */
fun makerWorldModelId(url: String): Long? = Regex("/models/(\\d+)").find(url)?.groupValues?.get(1)?.toLongOrNull()

/**
 * Lê a coleção: nome e total vêm de __NEXT_DATA__ (favorite / favoriteDesigns); os modelos vêm
 * dali e também dos links da página (para os que carregam ao rolar, em coleções grandes).
 */
private const val COLLECTION_JS = """
(function(){
  var out={title:'', total:0, items:[]}; var seen={};
  function add(id,t,c){ if(!id||seen[id]) return; seen[id]=1; out.items.push({id:id,title:t||'',cover:c||''}); }
  try{
    var pp=JSON.parse(document.getElementById('__NEXT_DATA__').textContent).props.pageProps;
    var f=pp.favorite||{}; out.title=f.titleTranslated||f.title||''; out.total=f.designCnt||0;
    var fd=pp.favoriteDesigns||{}; if(fd.total) out.total=Math.max(out.total, fd.total);
    (fd.hits||[]).forEach(function(h){ add(h.id, h.titleTranslated||h.title, h.cover); });
  }catch(e){}
  // sem __NEXT_DATA__ não é página do MakerWorld (ex.: verificação de segurança): o h1 não é o nome da coleção
  if(!out.title && document.getElementById('__NEXT_DATA__')){ var h=document.querySelector('h1'); if(h) out.title=h.textContent.trim(); }
  document.querySelectorAll('a[href*="/models/"]').forEach(function(a){
    var m=(a.getAttribute('href')||'').match(/\/models\/(\d+)/); if(!m) return;
    var img=a.querySelector('img'); var t=(img&&img.getAttribute('alt'))||a.getAttribute('title')||a.textContent.trim();
    add(parseInt(m[1]), t, img?(img.getAttribute('src')||''):'');
  });
  return JSON.stringify(out);
})()
"""

private fun parseCollection(raw: String?): MwCollection? = runCatching {
    val o = JSONObject(JSONArray("[$raw]").getString(0))
    val arr = o.optJSONArray("items") ?: JSONArray()
    val items = (0 until arr.length()).map { i ->
        val it = arr.getJSONObject(i)
        MwCollectionItem(it.optLong("id"), it.optString("title").trim(), it.optString("cover"))
    }.filter { it.modelId > 0 }
    val total = o.optInt("total")
    // links extras da página (ex.: sugestões) não entram: limita ao total informado pela coleção
    MwCollection(o.optString("title").trim(), total, if (total > 0) items.take(total) else items)
}.getOrNull()

private suspend fun WebView.eval(js: String): String? = suspendCancellableCoroutine { c -> evaluateJavascript(js) { c.resume(it) } }

/**
 * Abre a coleção num WebView, lê os modelos e rola a página até juntar todos.
 * Se a coleção for privada ou o site pedir verificação, a página aparece para você entrar
 * (login com e-mail e senha; o Google não permite login dentro de WebView).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MakerWorldCollectionFetcher(url: String, onResult: (MwCollection) -> Unit) {
    var status by remember(url) { mutableStateOf("Abrindo a coleção no MakerWorld…") }
    var showPage by remember(url) { mutableStateOf(false) }
    var webView by remember(url) { mutableStateOf<WebView?>(null) }
    var done by remember(url) { mutableStateOf(false) }
    var retry by remember(url) { mutableStateOf(0) }

    LaunchedEffect(webView, retry) {
        val wv = webView ?: return@LaunchedEffect
        var best: MwCollection? = null
        var stale = 0
        var waited = 0
        while (!done && waited < 240) {          // até ~3 minutos
            delay(800); waited++
            val c = parseCollection(wv.eval(COLLECTION_JS))
            if (c == null || (c.items.isEmpty() && c.title.isBlank())) {
                if (waited == 12) { showPage = true; status = "Se o site pedir verificação, conclua abaixo. Se a coleção for privada, entre na sua conta (e-mail e senha) e toque em Tentar de novo." }
                continue
            }
            if (best == null || c.items.size > best.items.size) { best = c; stale = 0 } else stale++
            val b = best
            status = "Lendo “${b.title}”: ${b.items.size}" + (if (b.total > 0) " de ${b.total}" else "") + " modelos…"
            val complete = b.total > 0 && b.items.size >= b.total
            if (complete || stale >= 5) { done = true; onResult(b); return@LaunchedEffect }
            // carrega o resto: rola até o fim da página
            wv.eval("window.scrollTo(0, document.body.scrollHeight); 1")
        }
        if (!done) status = "Não consegui ler a coleção. Confira se o link está certo ou se a coleção é pública."
    }

    if (done) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (showPage) TextButton(onClick = { webView?.loadUrl(url); retry++ }) { Text("Tentar de novo") }
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(if (showPage) 420.dp else 1.dp),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = false
                    }
                    loadUrl(url)
                    webView = this
                }
            },
            onRelease = { CookieManager.getInstance().flush(); it.stopLoading(); it.destroy() },
        )
    }
}

// ======================= página "Coleções" do perfil (várias de uma vez) =======================

data class MwCollectionRef(val id: Long, val title: String, val count: Int, val url: String)

/** Página de coleções de um perfil: ".../@usuario/collections". */
fun isMakerWorldProfileCollections(url: String) = isMakerWorld(url) && Regex("/@[^/]+/collections").containsMatchIn(url)

/** Lê os cartões de coleção da página do perfil: link, nome e quantidade de modelos. */
private const val PROFILE_JS = """
(function(){
  var out=[]; var seen={};
  document.querySelectorAll('a[href*="/collections/"]').forEach(function(a){
    var href=a.getAttribute('href')||''; var m=href.match(/\/collections\/(\d+)(?:-([^/?#]*))?/); if(!m||seen[m[1]]) return;
    seen[m[1]]=1;
    var txt=(a.innerText||'').replace(/\s+/g,' ').trim();
    var c=txt.match(/^(?:\+\d+\s+|(?:0\s+){1,4})?(.*?)\s+(\d+)\s+(?:modelos?|models?)\b/i);
    var slug=(m[2]||'').replace(/-/g,' ');
    out.push({id:parseInt(m[1]), title:(c?c[1]:'')||slug, count:c?parseInt(c[2]):0, href:href});
  });
  return JSON.stringify(out);
})()
"""

private fun parseProfile(raw: String?): List<MwCollectionRef> = runCatching {
    val arr = JSONArray(JSONArray("[$raw]").getString(0))
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        val href = o.optString("href")
        val title = o.optString("title").trim().removePrefix("Padrão ").removePrefix("Default ").let {
            // a coleção padrão aparece como "Padrão Default Collection"
            if (it.equals("Collection", true)) "Default Collection" else it
        }
        MwCollectionRef(o.optLong("id"), title, o.optInt("count"),
            if (href.startsWith("http")) href else "https://makerworld.com$href")
    }.filter { it.id > 0 }
}.getOrDefault(emptyList())

/** Abre a página de coleções do perfil, rola até listar todas e devolve a lista. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MakerWorldProfileCollectionsFetcher(url: String, onResult: (List<MwCollectionRef>) -> Unit) {
    var status by remember(url) { mutableStateOf("Abrindo suas coleções no MakerWorld…") }
    var showPage by remember(url) { mutableStateOf(false) }
    var webView by remember(url) { mutableStateOf<WebView?>(null) }
    var done by remember(url) { mutableStateOf(false) }
    var retry by remember(url) { mutableStateOf(0) }

    LaunchedEffect(webView, retry) {
        val wv = webView ?: return@LaunchedEffect
        var best = emptyList<MwCollectionRef>(); var stale = 0; var waited = 0
        while (!done && waited < 150) {
            delay(900); waited++
            val list = parseProfile(wv.eval(PROFILE_JS))
            if (list.isEmpty()) {
                if (waited == 12) { showPage = true; status = "Se pedir login, entre com e-mail e senha abaixo e toque em Tentar de novo." }
                continue
            }
            if (list.size > best.size) { best = list; stale = 0 } else stale++
            status = "Encontrei ${best.size} coleção(ões)…"
            if (stale >= 4) { done = true; onResult(best); return@LaunchedEffect }
            wv.eval("window.scrollTo(0, document.body.scrollHeight); 1")
        }
        if (!done) status = "Não consegui ler suas coleções. Confira o link (…/@seu_usuario/collections)."
    }

    if (done) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (showPage) TextButton(onClick = { webView?.loadUrl(url); retry++ }) { Text("Tentar de novo") }
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(if (showPage) 420.dp else 1.dp),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    CookieManager.getInstance().setAcceptCookie(true)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = false
                    }
                    loadUrl(url)
                    webView = this
                }
            },
            onRelease = { CookieManager.getInstance().flush(); it.stopLoading(); it.destroy() },
        )
    }
}
