package com.calc3d.app.util

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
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
import com.calc3d.app.data.ProjectVersion
import com.calc3d.app.data.VersionFilament
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

data class WebMeta(
    val title: String,
    val imageUrl: String,
    /** Versões ("Arquivos de impressão") do modelo. */
    val versions: List<ProjectVersion> = emptyList(),
    /** Versão indicada no link (#profileId-...), se houver. */
    val linkedVersionId: Long? = null,
)

/**
 * Lê do HTML do MakerWorld: título, capa e as versões (id, nome, capa, tempo, peso e gramas por cor).
 * Usa os dados embutidos da página (__NEXT_DATA__); se não houver, cai para as tags og:title/og:image.
 */
private const val EXTRACT_JS = """
(function(){
  function m(p){var e=document.querySelector('meta[property="'+p+'"]')||document.querySelector('meta[name="'+p+'"]');return e?e.getAttribute('content'):'';}
  var out={title:m('og:title')||document.title||'', image:m('og:image')||m('twitter:image')||'', versions:[]};
  function fromDesign(g){
      out.title=g.titleTranslated||g.title||out.title; out.image=g.coverUrl||out.image; out.defaultId=g.defaultInstanceId||0;
      out.versions=[];
      (g.instances||[]).forEach(function(i){
        out.versions.push({id:i.id, title:i.titleTranslated||i.title||'', cover:i.cover||'', seconds:i.prediction||0, grams:i.weight||0,
          filaments:(i.instanceFilaments||[]).map(function(f){return {type:f.type||'PLA', color:f.color||'#9E9E9E', grams:parseFloat(f.usedG)||0};})});
      });
  }
  try{
    var d=JSON.parse(document.getElementById('__NEXT_DATA__').textContent);
    var g=d.props.pageProps.design;
    if(g && g.instances && g.instances.length){ fromDesign(g); }
  }catch(e){}
  // plano B: dados do modelo pela API do próprio site (mesma origem, já passou pelo Cloudflare)
  if(!out.versions.length){
    var mm=location.pathname.match(/\/models\/(\d+)/);
    if(mm){
      if(window.__c3dDesign){ fromDesign(window.__c3dDesign); }
      else if(!window.__c3dReq){
        window.__c3dReq=1;
        fetch('/api/v1/design-service/design/'+mm[1],{credentials:'include'}).then(function(r){return r.json();})
          .then(function(j){ window.__c3dDesign=j; }).catch(function(){ window.__c3dReq=0; });
      }
    }
  }
  out.hasVersions=out.versions.length>0;
  return JSON.stringify(out);
})()
"""

fun linkedVersionId(url: String): Long? = Regex("profileId-(\\d+)").find(url)?.groupValues?.get(1)?.toLongOrNull()

fun parseMeta(raw: String, url: String): WebMeta? = runCatching {
    val o = JSONObject(JSONArray("[$raw]").getString(0))
    val title = o.optString("title").replace(Regex("\\s*[|-]\\s*(Modelo|Free|MakerWorld).*$", RegexOption.IGNORE_CASE), "").trim()
    if (title.startsWith("Just a moment", true) || title.startsWith("Um momento", true)) return null
    val arr = o.optJSONArray("versions") ?: JSONArray()
    val versions = (0 until arr.length()).map { i ->
        val v = arr.getJSONObject(i)
        val fa = v.optJSONArray("filaments") ?: JSONArray()
        ProjectVersion(
            id = v.optLong("id"), title = v.optString("title").ifBlank { "Versão ${i + 1}" }, imageUrl = v.optString("cover"),
            grams = v.optDouble("grams", 0.0), hours = v.optDouble("seconds", 0.0) / 3600.0,
            filaments = (0 until fa.length()).map { j ->
                val f = fa.getJSONObject(j)
                VersionFilament(f.optString("type", "PLA"), f.optString("color", "#9E9E9E"), f.optDouble("grams", 0.0))
            },
        )
    }
    val image = o.optString("image")
    if (image.isBlank() && versions.isEmpty()) return null
    WebMeta(title, image, versions, linkedVersionId(url) ?: o.optLong("defaultId").takeIf { it > 0 })
}.getOrNull()

/**
 * Busca automática, embutida na tela: abre a página num WebView (o MakerWorld fica atrás do Cloudflare,
 * então uma requisição HTTP simples é bloqueada). Fica invisível; se o site pedir verificação, a página aparece.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MakerWorldFetcher(url: String, onResult: (WebMeta) -> Unit, onGiveUp: () -> Unit = {}) {
    var status by remember(url) { mutableStateOf("Buscando nome, imagem e versões no MakerWorld…") }
    var showPage by remember(url) { mutableStateOf(false) }
    var webView by remember(url) { mutableStateOf<WebView?>(null) }
    var done by remember(url) { mutableStateOf(false) }
    var failed by remember(url) { mutableStateOf(false) }

    // resultado sem versões só é aceito depois de várias tentativas (a página/API pode ainda estar carregando)
    var imageOnly by remember(url) { mutableStateOf<WebMeta?>(null) }
    var imageOnlyTries by remember(url) { mutableStateOf(0) }
    fun tryExtract(view: WebView) {
        if (done) return
        view.evaluateJavascript(EXTRACT_JS) { raw ->
            if (done) return@evaluateJavascript
            val meta = parseMeta(raw ?: return@evaluateJavascript, url) ?: return@evaluateJavascript
            if (meta.versions.isNotEmpty() || makerWorldModelId(url) == null) { done = true; onResult(meta); return@evaluateJavascript }
            imageOnly = meta; imageOnlyTries++
            if (imageOnlyTries >= 12) { done = true; onResult(meta) }   // ~9 s sem versões: segue só com nome e imagem
        }
    }

    LaunchedEffect(webView) {
        val wv = webView ?: return@LaunchedEffect
        repeat(40) { i ->
            delay(750)
            if (done) return@LaunchedEffect
            tryExtract(wv)
            if (i == 10) { showPage = true; status = "Se aparecer uma verificação do site, conclua-a abaixo." }
        }
        if (!done) { failed = true; status = "Não consegui ler a página. Use “Galeria” para a imagem."; onGiveUp() }
    }

    if (done) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!failed) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(status, style = MaterialTheme.typography.bodySmall,
                color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!failed) AndroidView(
            modifier = Modifier.fillMaxWidth().height(if (showPage) 360.dp else 1.dp),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadsImagesAutomatically = showPage
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String?) { tryExtract(view) }
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = false
                    }
                    loadUrl(url)
                    webView = this
                }
            },
            onRelease = { it.stopLoading(); it.destroy() },
        )
    }
}

/** Versão em diálogo (botão "Do link" / "Buscar versões"). */
@Composable
fun MakerWorldFetchDialog(url: String, onResult: (WebMeta) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
        title = { Text("MakerWorld") },
        text = { MakerWorldFetcher(url, onResult) },
    )
}
