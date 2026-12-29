package me.mudkip.moememos.ui.page.memos

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.DrawerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import me.mudkip.moememos.ui.component.ActionIconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import kotlinx.coroutines.launch
import me.mudkip.moememos.R
import me.mudkip.moememos.ext.navigateSingleTop
import me.mudkip.moememos.ext.string
import me.mudkip.moememos.ui.page.common.AppRoute

@Composable
fun UntaggedMemoPage(
    drawerState: DrawerState? = null,
    backStack: NavBackStack<NavKey>
) {
    MemoBrowserShortcuts(backStack)
    MemoBrowser { onMemoClick ->
        UntaggedMemoPageContent(drawerState, backStack, onMemoClick)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UntaggedMemoPageContent(
    drawerState: DrawerState? = null,
    backStack: NavBackStack<NavKey>,
    onMemoClick: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(R.string.untagged.string) },
                navigationIcon = {
                    if (drawerState != null) {
                        ActionIconButton(label = R.string.menu.string, onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Filled.Menu, contentDescription = R.string.menu.string)
                        }
                    }
                },
            )
        },

        content = { innerPadding ->
            MemosList(
                onMemoClick = onMemoClick,
                contentPadding = innerPadding,
                untaggedOnly = true,
                onTagClick = { tag ->
                    backStack.navigateSingleTop(AppRoute.Tag(tag))
                }
            )
        }
    )
}
