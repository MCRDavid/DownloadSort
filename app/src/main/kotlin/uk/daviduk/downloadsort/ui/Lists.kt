package uk.daviduk.downloadsort.ui

import android.webkit.MimeTypeMap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uk.daviduk.downloadsort.DownloadSortApp
import uk.daviduk.downloadsort.core.Kind
import uk.daviduk.downloadsort.core.Sizes
import uk.daviduk.downloadsort.core.Win
import uk.daviduk.downloadsort.data.Item

private fun kind(item: Item) = Kind.of(item.name, MimeTypeMap.getSingleton().getMimeTypeFromExtension(Kind.ending(item.name)))

/** This test build shows no small pictures. */
object Thumbs { fun clear() = Unit }

private val DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK)

@Composable
private fun Thumb(item: Item) =
    Box(Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.secondaryContainer), Alignment.Center) {
        Text(Kind.ending(item.name).ifEmpty { "file" }.uppercase().take(5), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
    }

@Composable
private fun FileRow(item: Item, root: String) = Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(12.dp)) {
    Thumb(item)
    Column(Modifier.weight(1f)) {
        Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val date = DATE.format(Instant.ofEpochMilli(item.modified).atZone(ZoneId.systemDefault()))
        val folder = if (item.folder == root) "" else "\nIn ${item.folder.removePrefix("$root/")}"
        Quiet("${kind(item).title}, ${Sizes.words(item.bytes)}, $date$folder")
        item.reason?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
    }
}

@Composable
fun WinScreen(app: DownloadSortApp, win: Win, onBack: () -> Unit) = Page(win.title, onBack) { pad ->
    val items = load(app, win) { it.db.items(win) }.value ?: return@Page
    LazyColumn(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp)) {
        item { Quiet(if (items.isEmpty()) "None left." else "${win.about} ${count(items.size, "file")}, ${Sizes.words(items.sumOf { it.bytes })}.", Modifier.padding(bottom = 8.dp)) }
        items(items, key = { it.id }) { FileRow(it, app.root.path) }
    }
}

private enum class Order(val title: String, val by: Comparator<Item>) {
    NEWEST("Newest", compareByDescending { it.modified }),
    OLDEST("Oldest", compareBy { it.modified }),
    LARGEST("Largest", compareByDescending { it.bytes }),
    NAME("Name", compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }),
}

@Composable
fun AllFilesScreen(app: DownloadSortApp, onBack: () -> Unit) = Page("All files", onBack) { pad ->
    val all = load(app) { it.db.items() }.value ?: return@Page
    var search by rememberSaveable { mutableStateOf("") }
    var order by rememberSaveable { mutableStateOf(Order.NEWEST) }
    val list = rememberLazyListState()
    // The words may be anywhere in the name or its folder, in any order.
    val shown by produceState<List<Item>?>(null, all, search, order) {
        value = withContext(Dispatchers.Default) {
            val words = search.trim().split(' ').filter { it.isNotEmpty() }
            all.filter { i -> val text = i.path.removePrefix(app.root.path); words.all { text.contains(it, ignoreCase = true) } }.sortedWith(order.by)
        }
    }
    // Back to the top for a new search or order, but not when the screen is only opened again.
    var seen by rememberSaveable { mutableStateOf("$search|$order") }
    LaunchedEffect(search, order) { if (seen != "$search|$order") { seen = "$search|$order"; list.scrollToItem(0) } }
    Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp)) {
        OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), label = { Text("Search names and folders") }, singleLine = true)
        Row(Modifier.padding(vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
            Order.entries.forEach { o -> FilterChip(order == o, { order = o }, { Text(o.title) }) }
        }
        val items = shown ?: return@Column
        LazyColumn(Modifier.fillMaxSize(), list) {
            item { Quiet("${count(items.size, "file")}, ${Sizes.words(items.sumOf { it.bytes })}") }
            items(items, key = { it.id }) { FileRow(it, app.root.path) }
        }
    }
}
