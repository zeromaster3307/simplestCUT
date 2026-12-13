package app.simplestcut.gallery

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import app.simplestcut.R

/** Suche in der Galerie. Liegt beim Aufrufer der Galerie, damit sie beim Öffnen eines Videos erhalten bleibt. */
class GallerySearch {
    /** null = Suche ist zu. */
    var query by mutableStateOf<String?>(null)
        private set

    /** Scrollposition vor der Suche, -1 = nichts wiederherzustellen. */
    private var returnIndex = -1

    fun open(scrollIndex: Int) {
        returnIndex = scrollIndex
        query = ""
    }

    fun update(text: String) {
        query = text
    }

    fun close() {
        query = null
    }

    fun takeReturnIndex(): Int = returnIndex.also { returnIndex = -1 }
}

/** Alle Wörter müssen im Dateinamen oder Ordnernamen vorkommen, Gross-/Kleinschreibung egal. Leere Suche: alles. */
fun List<VideoItem>.matching(query: String?): List<VideoItem> {
    val words = query.orEmpty().split(' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return this
    return filter { v -> words.all { v.name.contains(it, ignoreCase = true) || v.folder.contains(it, ignoreCase = true) } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchTopBar(query: String, placeholder: String, onChange: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    // Tastatur nur beim Öffnen der Suche, nicht bei der Rückkehr aus einem Video oder der Auswahl.
    LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.search_end))
            }
        },
        title = {
            TextField(
                value = query,
                onValueChange = onChange,
                placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Search,
                ),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        actions = {
            if (query.isNotEmpty()) {
                IconButton(onClick = {
                    onChange("")
                    focus.requestFocus()
                }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.search_clear))
                }
            }
        },
    )
}
