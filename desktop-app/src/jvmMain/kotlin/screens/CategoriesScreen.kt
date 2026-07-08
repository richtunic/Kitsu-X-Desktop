package screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import kotlinx.coroutines.launch
import tachiyomi.domain.category.anime.repository.AnimeCategoryRepository
import tachiyomi.domain.category.manga.repository.MangaCategoryRepository
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.model.CategoryUpdate
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private val CategoryPink = Color(0xFFFF2D7A)
private val CategoryRed = Color(0xFFE50914)
private val CategorySurface = Color(0xFF101010)

class CategoriesScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val animeRepo = remember { Injekt.get<AnimeCategoryRepository>() }
        val mangaRepo = remember { Injekt.get<MangaCategoryRepository>() }
        val animeCategories by animeRepo.getAllAnimeCategoriesAsFlow().collectAsState(initial = emptyList())
        val mangaCategories by mangaRepo.getAllMangaCategoriesAsFlow().collectAsState(initial = emptyList())
        var selectedTab by remember { mutableStateOf(0) }
        var editTarget by remember { mutableStateOf<Category?>(null) }
        var deleteTarget by remember { mutableStateOf<Category?>(null) }
        var showCreate by remember { mutableStateOf(false) }

        val activeCategories = if (selectedTab == 0) {
            animeCategories.sortedBy { it.order }
        } else {
            mangaCategories.sortedBy { it.order }
        }

        fun categoryExists(name: String, exceptId: Long? = null): Boolean {
            return activeCategories.any { it.id != exceptId && it.name.equals(name.trim(), ignoreCase = true) }
        }

        fun createCategory(name: String) {
            scope.launch {
                val category = Category(
                    id = 0,
                    name = name.trim(),
                    order = (activeCategories.maxOfOrNull { it.order } ?: -1L) + 1L,
                    flags = 0,
                    hidden = false,
                )
                if (selectedTab == 0) animeRepo.insertAnimeCategory(category) else mangaRepo.insertMangaCategory(category)
            }
        }

        fun updateCategory(update: CategoryUpdate) {
            scope.launch {
                if (selectedTab == 0) animeRepo.updatePartialAnimeCategory(update) else mangaRepo.updatePartialMangaCategory(update)
            }
        }

        fun deleteCategory(category: Category) {
            scope.launch {
                if (selectedTab == 0) animeRepo.deleteAnimeCategory(category.id) else mangaRepo.deleteMangaCategory(category.id)
            }
        }

        fun moveCategory(fromIndex: Int, direction: Int) {
            val toIndex = fromIndex + direction
            if (toIndex !in activeCategories.indices) return
            val reordered = activeCategories.toMutableList().also { list ->
                val item = list.removeAt(fromIndex)
                list.add(toIndex, item)
            }
            val updates = reordered.mapIndexed { index, category ->
                CategoryUpdate(id = category.id, order = index.toLong())
            }
            scope.launch {
                if (selectedTab == 0) animeRepo.updatePartialAnimeCategories(updates) else mangaRepo.updatePartialMangaCategories(updates)
            }
        }

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(88.dp).padding(horizontal = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { navigator.pop() }, modifier = Modifier.size(42.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Text("Categorías", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Medium)
                }

                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = Color.Black,
                    contentColor = CategoryPink,
                    indicator = { positions ->
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(positions[selectedTab]).height(3.dp),
                            color = CategoryPink,
                        )
                    },
                ) {
                    listOf("Anime", "Manga").forEachIndexed { index, label ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = {
                                Text(
                                    label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (selectedTab == index) CategoryPink else Color.White,
                                    fontWeight = FontWeight.Bold,
                                )
                            },
                        )
                    }
                }
                HorizontalDivider(color = Color(0xFF2A252A))

                if (activeCategories.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "Aún no hay categorías existentes.",
                            color = Color(0xFFB8AAB0),
                            fontSize = 15.sp,
                            lineHeight = 17.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 32.dp),
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(activeCategories, key = { _, item -> item.id }) { index, category ->
                            CategoryRow(
                                category = category,
                                canMoveUp = index > 0,
                                canMoveDown = index < activeCategories.lastIndex,
                                onMoveUp = { moveCategory(index, -1) },
                                onMoveDown = { moveCategory(index, 1) },
                                onRename = { editTarget = category },
                                onToggleHidden = { updateCategory(CategoryUpdate(id = category.id, hidden = !category.hidden)) },
                                onDelete = { deleteTarget = category },
                            )
                        }
                    }
                }
            }

            Button(
                onClick = { showCreate = true },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC2185B)),
                shape = RoundedCornerShape(22.dp),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.align(Alignment.BottomEnd).padding(24.dp).height(52.dp).width(138.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Añadir", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }

        if (showCreate) {
            CategoryNameDialog(
                title = "Añadir categoría",
                initialName = "",
                exists = { categoryExists(it) },
                onDismiss = { showCreate = false },
                onConfirm = {
                    createCategory(it)
                    showCreate = false
                },
            )
        }

        editTarget?.let { category ->
            CategoryNameDialog(
                title = "Renombrar categoría",
                initialName = category.name,
                exists = { categoryExists(it, category.id) },
                onDismiss = { editTarget = null },
                onConfirm = {
                    updateCategory(CategoryUpdate(id = category.id, name = it.trim()))
                    editTarget = null
                },
            )
        }

        deleteTarget?.let { category ->
            AlertDialog(
                onDismissRequest = { deleteTarget = null },
                containerColor = CategorySurface,
                title = { Text("Eliminar categoría", color = Color.White, fontWeight = FontWeight.Bold) },
                text = { Text("Se eliminará \"${category.name}\". Los títulos no se borran.", color = Color(0xFFB8AAB0)) },
                confirmButton = {
                    TextButton(onClick = {
                        deleteCategory(category)
                        deleteTarget = null
                    }) { Text("Eliminar", color = CategoryRed, fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { deleteTarget = null }) { Text("Cancelar", color = Color.Gray) }
                },
            )
        }
    }
}

@Composable
private fun CategoryRow(
    category: Category,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRename: () -> Unit,
    onToggleHidden: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(CategorySurface)
            .clickable(onClick = onRename)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Menu, null, tint = Color(0xFFE7D6DC), modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(20.dp))
        Text(
            category.name,
            color = if (category.hidden) Color(0xFF8F8086) else Color(0xFFE7D6DC),
            fontSize = 15.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Default.KeyboardArrowUp, null, tint = if (canMoveUp) Color(0xFFE7D6DC) else Color(0xFF4A4045))
        }
        IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Default.KeyboardArrowDown, null, tint = if (canMoveDown) Color(0xFFE7D6DC) else Color(0xFF4A4045))
        }
        IconButton(onClick = onRename, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Default.Edit, null, tint = Color(0xFFE7D6DC), modifier = Modifier.size(21.dp))
        }
        IconButton(onClick = onToggleHidden, modifier = Modifier.size(40.dp)) {
            Icon(
                if (category.hidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                null,
                tint = Color(0xFFE7D6DC),
                modifier = Modifier.size(22.dp),
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Default.Delete, null, tint = Color(0xFFE7D6DC), modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun CategoryNameDialog(
    title: String,
    initialName: String,
    exists: (String) -> Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    val cleanName = name.trim()
    val error = cleanName.isNotBlank() && exists(cleanName)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CategorySurface,
        title = { Text(title, color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    isError = error,
                    label = { Text("Nombre", color = Color.Gray) },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFF161616),
                        unfocusedContainerColor = Color(0xFF161616),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedIndicatorColor = CategoryPink,
                        unfocusedIndicatorColor = Color(0xFF333333),
                    ),
                )
                if (error) {
                    Text("Ya existe una categoría con ese nombre.", color = CategoryRed, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = cleanName.isNotBlank() && !error,
                onClick = { onConfirm(cleanName) },
            ) { Text("Guardar", color = CategoryPink, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = Color.Gray) }
        },
    )
}
