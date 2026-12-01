package app.textstatus

import android.graphics.Paint
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Green = Color(0xFF128C7E)

@Composable
fun TextStatusApp(act: MainActivity) {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) darkColorScheme(primary = Color(0xFF4DB6AC), onPrimary = Color.Black, background = Color(0xFF121212), surface = Color(0xFF1C1C1E))
    else lightColorScheme(primary = Green, onPrimary = Color.White, background = Color(0xFFF6F7F8), surface = Color.White)
    MaterialTheme(colorScheme = scheme) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Screen(act) } }
}

private enum class Target { Bg, Bg2, Text }

@Composable
private fun Screen(act: MainActivity) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val ed = remember { Editor(store) }
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showHistory by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf<Target?>(null) }
    val favColors = remember { mutableStateListOf<Int>().apply { addAll(store.favColors()) } }
    var favFont by remember { mutableStateOf(store.favFont()) }
    val d = ed.d

    val firstRun = remember { !store.hasDesign() }
    if (firstRun) LaunchedEffect(Unit) { ed.change { it.copy(text = ctx.getString(R.string.initial_text)) } }
    LaunchedEffect(d) { delay(300); store.saveDesign(d) }

    fun toast(id: Int) = Toast.makeText(ctx, id, Toast.LENGTH_SHORT).show()
    fun export(after: suspend (android.graphics.Bitmap) -> Unit) {
        if (d.text.isBlank()) { toast(R.string.need_text); return }
        scope.launch {
            val bmp = withContext(Dispatchers.Default) { Export.render(ctx, d) }
            store.addHistory(d)
            after(bmp)
        }
    }
    fun save() = act.withStoragePermission {
        export { bmp ->
            val ok = withContext(Dispatchers.IO) { Export.saveToGallery(ctx, bmp) }
            toast(if (ok) R.string.saved else R.string.save_failed)
        }
    }
    fun share() = export { bmp ->
        val i = withContext(Dispatchers.IO) { Export.shareIntent(ctx, bmp) }
        if (i != null) ctx.startActivity(i) else toast(R.string.save_failed)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.app_name), fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconBtn(UndoIcon, stringResource(R.string.undo), ed.canUndo) { ed.undo() }
            IconBtn(UndoIcon, stringResource(R.string.redo), ed.canRedo, mirror = true) { ed.redo() }
            TextButton(onClick = { showHistory = true }) { Text(stringResource(R.string.history)) }
        }
        // the preview is the most prominent element
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Preview(d, Modifier.fillMaxHeight().aspectRatio(9f / 16f))
        }
        Spacer(Modifier.height(6.dp))
        val tabs = listOf(R.string.tab_text, R.string.tab_bg, R.string.tab_color, R.string.tab_font, R.string.tab_style)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            tabs.forEachIndexed { i, r ->
                FilterChip(selected = tab == i, onClick = { tab = i }, label = { Text(stringResource(r)) })
            }
        }
        Box(Modifier.fillMaxWidth().height(172.dp).padding(vertical = 6.dp)) {
            when (tab) {
                0 -> TextTab(d.text) { t -> ed.change("text") { it.copy(text = t) } }
                1 -> BgTab(d, ed, favColors, { picker = it }, { favColors.toggle(it, store) })
                2 -> ColorTab(d, ed, favColors, { picker = Target.Text }, { favColors.toggle(it, store) })
                3 -> FontTab(d, ed, favFont) { favFont = it; store.setFavFont(it) }
                else -> StyleTab(d, ed)
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { save() }, modifier = Modifier.weight(1f).height(50.dp)) { Text(stringResource(R.string.save), fontSize = 16.sp) }
            FilledTonalButton(onClick = { share() }, modifier = Modifier.weight(1f).height(50.dp)) { Text(stringResource(R.string.share), fontSize = 16.sp) }
        }
    }

    picker?.let { t ->
        val cur = when (t) { Target.Bg -> d.bg; Target.Bg2 -> d.bg2; Target.Text -> d.textColor }
        ColorPickerDialog(cur, onDismiss = { picker = null }) { c ->
            picker = null
            when (t) {
                Target.Bg -> ed.change { it.copy(bg = c) }
                Target.Bg2 -> ed.change { it.copy(bg2 = c) }
                Target.Text -> ed.change { it.copy(textColor = c) }
            }
        }
    }
    if (showHistory) HistoryDialog(store, onDismiss = { showHistory = false }) { h -> showHistory = false; ed.change { h } }
}

private fun MutableList<Int>.toggle(c: Int, store: Store) {
    if (contains(c)) remove(c) else add(0, c)
    store.setFavColors(this.take(24))
}

@Composable
private fun Preview(d: Design, modifier: Modifier) {
    val ctx = LocalContext.current
    Canvas(modifier.clip(RoundedCornerShape(14.dp)).border(1.dp, Color(0x22000000), RoundedCornerShape(14.dp))) {
        drawIntoCanvas { c ->
            val nc = c.nativeCanvas
            nc.save()
            val s = size.width / Renderer.W
            nc.scale(s, s)
            Renderer.draw(nc, ctx, d)
            nc.restore()
        }
    }
}

@Composable
private fun TextTab(text: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = text, onValueChange = onChange, modifier = Modifier.fillMaxSize(),
        placeholder = { Text(stringResource(R.string.hint)) },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        trailingIcon = { if (text.isNotEmpty()) Text("✕", Modifier.clickable { onChange("") }.padding(12.dp)) },
    )
}

@Composable
private fun Swatch(c: Int, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(38.dp).clip(CircleShape).background(Color(c))
            .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else Color(0x33808080), CircleShape)
            .clickable(onClick = onClick)
    )
}

@Composable
private fun ColorRow(colors: List<Int>, selected: Int, onPick: (Int) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        items(colors) { c -> Swatch(c, c == selected) { onPick(c) } }
    }
}

@Composable
private fun BgTab(d: Design, ed: Editor, favs: List<Int>, openPicker: (Target) -> Unit, toggleFav: (Int) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ColorRow(Palette.backgrounds, d.bg) { c -> ed.change { it.copy(bg = c) } }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(onClick = { openPicker(Target.Bg) }, label = { Text(stringResource(R.string.custom)) })
            AssistChip(onClick = { ed.change { ColorMath.randomDesign(it) } }, label = { Text("🎲 " + stringResource(R.string.random)) })
            AssistChip(onClick = { toggleFav(d.bg) }, label = { Text(if (d.bg in favs) "★" else "☆") })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.gradient), Modifier.weight(1f))
            Switch(d.gradient, { g -> ed.change { it.copy(gradient = g) } })
        }
        if (d.gradient) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(Color(d.bg2)).border(1.dp, Color(0x33808080), CircleShape).clickable { openPicker(Target.Bg2) })
                listOf("↓", "↘", "↗", "→").forEachIndexed { i, s ->
                    FilterChip(selected = d.gradDir == i, onClick = { ed.change { it.copy(gradDir = i) } }, label = { Text(s) })
                }
            }
            ColorRow(Palette.backgrounds, d.bg2) { c -> ed.change { it.copy(bg2 = c) } }
        }
        if (favs.isNotEmpty()) {
            Text(stringResource(R.string.favorites), fontSize = 12.sp)
            ColorRow(favs, -1) { c -> ed.change { it.copy(bg = c) } }
        }
    }
}

@Composable
private fun ColorTab(d: Design, ed: Editor, favs: List<Int>, openPicker: () -> Unit, toggleFav: (Int) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.suggested), fontSize = 12.sp)
        ColorRow(ColorMath.suggestions(d), d.textColor) { c -> ed.change { it.copy(textColor = c) } }
        ColorRow(Palette.texts, d.textColor) { c -> ed.change { it.copy(textColor = c) } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(onClick = openPicker, label = { Text(stringResource(R.string.custom)) })
            AssistChip(onClick = { toggleFav(d.textColor) }, label = { Text(if (d.textColor in favs) "★" else "☆") })
        }
        if (favs.isNotEmpty()) {
            Text(stringResource(R.string.favorites), fontSize = 12.sp)
            ColorRow(favs, d.textColor) { c -> ed.change { it.copy(textColor = c) } }
        }
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, shown: String, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(110.dp), fontSize = 13.sp)
        Slider(value, onChange, valueRange = range, modifier = Modifier.weight(1f))
        Text(shown, Modifier.width(44.dp), fontSize = 12.sp)
    }
}

@Composable
private fun FontTab(d: Design, ed: Editor, favFont: String, setFav: (String) -> Unit) {
    val ctx = LocalContext.current
    var cat by rememberSaveable { mutableIntStateOf(-1) }
    val cats = listOf(-1 to R.string.cat_all, 0 to R.string.cat_classic, 1 to R.string.cat_modern, 2 to R.string.cat_literary, 3 to R.string.cat_bold)
    val sample = d.text.lineSequence().firstOrNull { it.isNotBlank() }?.take(14) ?: stringResource(R.string.sample)
    val f = Fonts.byId(d.fontId)
    val col = MaterialTheme.colorScheme.onSurface.toArgb()
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            cats.forEach { (k, r) -> FilterChip(selected = cat == k, onClick = { cat = k }, label = { Text(stringResource(r)) }) }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Fonts.all.filter { cat == -1 || cat in it.cats }) { fd ->
                val sel = fd.id == d.fontId
                Column(
                    Modifier.width(132.dp).height(64.dp).clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(if (sel) 2.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else Color(0x33808080), RoundedCornerShape(10.dp))
                        .clickable { ed.change { it.copy(fontId = fd.id) } }.padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    val tf = remember(fd.id) { Renderer.typeface(ctx, fd, 600) }
                    Canvas(Modifier.fillMaxWidth().weight(1f)) {
                        drawIntoCanvas { c ->
                            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = 20.sp.toPx(); color = col; textAlign = Paint.Align.CENTER }
                            var s = sample; while (s.length > 1 && p.measureText(s) > size.width) s = s.dropLast(1)
                            c.nativeCanvas.drawText(s, size.width / 2, size.height * 0.7f, p)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(fd.name, fontSize = 10.sp, maxLines = 1, modifier = Modifier.weight(1f))
                        Text(if (fd.id == favFont) "★" else "☆", Modifier.clickable { setFav(fd.id) }.padding(start = 6.dp), fontSize = 16.sp)
                    }
                }
            }
        }
        val range = f.axis?.let { it.first.toFloat()..it.last.toFloat() } ?: 400f..800f
        LabeledSlider(stringResource(R.string.weight), d.weight.toFloat().coerceIn(range), range, d.weight.toString()) { v ->
            ed.change("weight") { it.copy(weight = v.toInt()) }
        }
    }
}

@Composable
private fun StyleTab(d: Design, ed: Editor) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        LabeledSlider(stringResource(R.string.size), d.size, 40f..220f, d.size.toInt().toString()) { v -> ed.change("size") { it.copy(size = v) } }
        LabeledSlider(stringResource(R.string.spacing), d.spacing, 0.9f..2.2f, "%.1f".format(d.spacing)) { v -> ed.change("spacing") { it.copy(spacing = v) } }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(R.string.left, R.string.center, R.string.right).forEachIndexed { i, r ->
                FilterChip(selected = d.align == i, onClick = { ed.change { it.copy(align = i) } }, label = { Text(stringResource(r)) })
            }
            Spacer(Modifier.weight(1f))
            OutlinedButton(onClick = { ed.reset() }) { Text(stringResource(R.string.reset)) }
        }
    }
}

@Composable
private fun ColorPickerDialog(initial: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val hsv0 = remember { ColorMath.hsv(initial) }
    var h by remember { mutableFloatStateOf(hsv0[0]) }
    var s by remember { mutableFloatStateOf(hsv0[1]) }
    var v by remember { mutableFloatStateOf(hsv0[2]) }
    val color = ColorMath.fromHsv(h, s, v)
    var hex by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(color) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp)).background(Color(color)).border(1.dp, Color(0x33808080), RoundedCornerShape(12.dp)))
                LabeledSlider(stringResource(R.string.hue), h, 0f..360f, h.toInt().toString()) { h = it; hex = "" }
                LabeledSlider(stringResource(R.string.sat), s, 0f..1f, "%.0f%%".format(s * 100)) { s = it; hex = "" }
                LabeledSlider(stringResource(R.string.bright), v, 0f..1f, "%.0f%%".format(v * 100)) { v = it; hex = "" }
                OutlinedTextField(
                    value = if (hex.isEmpty()) "#%06X".format(color and 0xFFFFFF) else hex,
                    onValueChange = { t ->
                        hex = t
                        val c = t.trim().removePrefix("#")
                        if (c.length == 6 && c.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
                            val col = (0xFF000000L or c.toLong(16)).toInt()
                            val x = ColorMath.hsv(col); h = x[0]; s = x[1]; v = x[2]
                        }
                    }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    )
}

@Composable
private fun HistoryDialog(store: Store, onDismiss: () -> Unit, onPick: (Design) -> Unit) {
    val ctx = LocalContext.current
    val items = remember { mutableStateListOf<Design>().apply { addAll(store.history()) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        title = { Text(stringResource(R.string.history)) },
        text = {
            if (items.isEmpty()) Text(stringResource(R.string.history_empty))
            else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.heightIn(max = 420.dp)) {
                items(items.toList()) { h ->
                    val thumb = remember(h) { Export.render(ctx, h, 0.2f).asImageBitmap() }
                    Row(Modifier.fillMaxWidth().clickable { onPick(h) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Image(thumb, null, Modifier.height(120.dp).aspectRatio(9f / 16f).clip(RoundedCornerShape(8.dp)))
                        Text(h.text.take(60), Modifier.weight(1f), maxLines = 3)
                        Text("✕", Modifier.clickable { store.removeHistory(h); items.remove(h) }.padding(10.dp))
                    }
                }
            }
        },
    )
}

@Composable
private fun IconBtn(icon: ImageVector, desc: String, enabled: Boolean, mirror: Boolean = false, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(icon, desc, Modifier.graphicsLayer { if (mirror) scaleX = -1f })
    }
}

private val UndoIcon: ImageVector = ImageVector.Builder("undo", 24.dp, 24.dp, 24f, 24f).path(fill = SolidColor(Color.Black)) {
    moveTo(12.5f, 8f); curveToRelative(-2.65f, 0f, -5.05f, 0.99f, -6.9f, 2.6f); lineTo(2f, 7f); verticalLineToRelative(9f); horizontalLineToRelative(9f)
    lineToRelative(-3.62f, -3.62f); curveToRelative(1.39f, -1.16f, 3.16f, -1.88f, 5.12f, -1.88f); curveToRelative(3.54f, 0f, 6.55f, 2.31f, 7.6f, 5.5f)
    lineToRelative(2.37f, -0.78f); curveTo(21.08f, 11.03f, 17.15f, 8f, 12.5f, 8f); close()
}.build()
