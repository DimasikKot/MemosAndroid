package me.mudkip.moememos.ui.page.resource

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Attachment
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.skydoves.sandwich.ApiResponse
import kotlinx.coroutines.launch
import me.mudkip.moememos.R
import me.mudkip.moememos.data.local.entity.ResourceEntity
import me.mudkip.moememos.ext.popBackStackIfLifecycleIsResumed
import me.mudkip.moememos.ext.string
import me.mudkip.moememos.ui.component.Attachment
import me.mudkip.moememos.ui.component.MemoImage
import me.mudkip.moememos.ui.component.VideoThumbnail
import me.mudkip.moememos.ui.component.openVideoResource
import me.mudkip.moememos.ui.component.resolveMimeType
import me.mudkip.moememos.viewmodel.LocalMemos
import me.mudkip.moememos.viewmodel.LocalUserState
import me.mudkip.moememos.viewmodel.ResourceListViewModel
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredGridItems

private enum class ResourceFilter {
    IMAGE,
    VIDEO,
    OTHER
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ResourceListPage(
    backStack: NavBackStack<NavKey>,
    viewModel: ResourceListViewModel = hiltViewModel()
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var selectedFilter by rememberSaveable { mutableStateOf(ResourceFilter.IMAGE) }
    val imageResources = viewModel.resources.filter { it.mimeType?.startsWith("image/") == true }
    val videoResources = viewModel.resources.filter { resolveMimeType(it).startsWith("video/") }
    val otherResources = viewModel.resources.filterNot {
        it.mimeType?.startsWith("image/") == true || resolveMimeType(it).startsWith("video/")
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = R.string.resources.string) },
                navigationIcon = {
                    IconButton(onClick = {
                        backStack.popBackStackIfLifecycleIsResumed(lifecycleOwner)
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = R.string.back.string)
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
            ) {
                ToggleButton(
                    checked = selectedFilter == ResourceFilter.IMAGE,
                    onCheckedChange = { if (it) selectedFilter = ResourceFilter.IMAGE },
                    modifier = Modifier
                        .weight(1f)
                        .semantics { role = Role.RadioButton },
                    shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
                    icon = { Icon(Icons.Outlined.Image, contentDescription = null) },
                ) {
                    Text(R.string.image.string)
                }
                ToggleButton(
                    checked = selectedFilter == ResourceFilter.VIDEO,
                    onCheckedChange = { if (it) selectedFilter = ResourceFilter.VIDEO },
                    modifier = Modifier
                        .weight(1f)
                        .semantics { role = Role.RadioButton },
                    icon = { Icon(Icons.Outlined.VideoLibrary, contentDescription = null) },
                ) {
                    Text(R.string.video.string)
                }
                ToggleButton(
                    checked = selectedFilter == ResourceFilter.OTHER,
                    onCheckedChange = { if (it) selectedFilter = ResourceFilter.OTHER },
                    modifier = Modifier
                        .weight(1f)
                        .semantics { role = Role.RadioButton },
                    shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                    icon = { Icon(Icons.Outlined.Attachment, contentDescription = null) },
                ) {
                    Text(R.string.other.string)
                }
            }

            when (selectedFilter) {
                ResourceFilter.IMAGE -> {
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Fixed(2),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalItemSpacing = 10.dp,
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        staggeredGridItems(imageResources, key = { it.identifier }) { resource ->
                            MemoImage(
                                url = resource.localUri ?: resource.uri,
                                resourceIdentifier = resource.identifier,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }
                    }
                }
                ResourceFilter.VIDEO -> {
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Fixed(2),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalItemSpacing = 10.dp,
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        staggeredGridItems(videoResources, key = { it.identifier }) { resource ->
                            ResourceVideoItem(
                                resource = resource,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }
                    }
                }
                ResourceFilter.OTHER -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = PaddingValues(bottom = 4.dp)
                    ) {
                        lazyItems(otherResources, key = { it.identifier }) { resource ->
                            Attachment(resource = resource)
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.loadResources()
    }
}

@Composable
private fun ResourceVideoItem(
    resource: ResourceEntity,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val memosViewModel = LocalMemos.current
    val okHttpClient = LocalUserState.current.okHttpClient
    val scope = rememberCoroutineScope()
    val downloads = remember { mutableStateMapOf<String, Float?>() }
    val videoKey = resource.identifier

    VideoThumbnail(
        resource = resource,
        modifier = modifier,
        isLoading = downloads.containsKey(videoKey),
        downloadProgress = downloads[videoKey],
        onClick = {
            if (!downloads.containsKey(videoKey)) {
                downloads[videoKey] = null
                scope.launch {
                    try {
                        openVideoResource(
                            context,
                            resource,
                            okHttpClient,
                            onProgress = { downloads[videoKey] = it }
                        ) { identifier, uri ->
                            if (memosViewModel.cacheResourceFile(identifier, uri) is ApiResponse.Success) {
                                memosViewModel.getResourceById(identifier)
                            } else {
                                null
                            }
                        }
                    } finally {
                        downloads.remove(videoKey)
                    }
                }
            }
        }
    )
}
