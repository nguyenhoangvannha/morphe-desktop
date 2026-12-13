/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-desktop
 */

package app.morphe.gui.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.morphe.engine.patches.RemotePatchSourceFactory
import app.morphe.gui.data.model.CatalogAppGroup
import app.morphe.gui.data.model.CatalogBundle
import app.morphe.gui.data.model.CatalogStoreApp
import app.morphe.gui.data.model.PatchSource
import app.morphe.gui.data.model.PatchSourceCatalog
import app.morphe.gui.data.model.PatchSourceType
import app.morphe.gui.data.repository.PatchSourceCatalogRepository
import app.morphe.gui.ui.icons.MorpheIcons
import app.morphe.gui.ui.theme.MorpheTheme
import app.morphe.gui.util.AppIconLoader
import app.morphe.gui.util.AvatarLoader
import app.morphe.morphe_desktop.generated.resources.*
import io.ktor.client.HttpClient
import java.util.UUID
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Searchable list of community patch sources, grouped by the app they patch. */
@Composable
internal fun PatchSourceCatalogPane(
    sources: List<PatchSource>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onAdd: (PatchSource) -> Unit,
) {
    val catalogRepository: PatchSourceCatalogRepository = koinInject()
    val httpClient: HttpClient = koinInject()
    val scope = rememberCoroutineScope()

    var catalogState by remember { mutableStateOf<Result<PatchSourceCatalog>?>(null) }
    var isLoadingCatalog by remember { mutableStateOf(false) }

    fun loadCatalog(forceRefresh: Boolean = false) {
        scope.launch {
            isLoadingCatalog = true
            catalogState = runCatching { catalogRepository.getCatalog(forceRefresh) }
            isLoadingCatalog = false
        }
    }

    LaunchedEffect(Unit) {
        loadCatalog()
    }

    val addedRepos = remember(sources) { sources.mapNotNullTo(mutableSetOf()) { repoKey(it.url) } }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        SlimSearchField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = stringResource(Res.string.patch_source_catalog_search_placeholder),
            modifier = Modifier.fillMaxWidth(),
        )

        val catalog = catalogState?.getOrNull()
        val appGroups = remember(catalog, searchQuery) {
            if (catalog != null) {
                catalogRepository.filterAppGroups(catalog, searchQuery)
            } else emptyList()
        }

        val expandedApps = remember(searchQuery) { mutableStateMapOf<String?, Boolean>() }

        val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 220.dp, max = 380.dp)
                .clip(MorpheTheme.shapes.small)
                .border(1.dp, borderColor, MorpheTheme.shapes.small)
                .padding(4.dp)
        ) {
            when {
                isLoadingCatalog -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = MorpheTheme.colors.primary,
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = stringResource(Res.string.patch_source_catalog_loading),
                                style = MorpheTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                catalogState?.isFailure == true -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(Res.string.patch_source_catalog_error),
                                style = MorpheTheme.typography.bodySmall,
                                color = MorpheTheme.colors.danger
                            )
                            MorpheButton(
                                label = stringResource(Res.string.patch_source_catalog_retry),
                                size = MorpheButtonSize.COMPACT,
                                variant = MorpheButtonVariant.OUTLINED,
                                onClick = { loadCatalog(forceRefresh = true) }
                            )
                        }
                    }
                }
                appGroups.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(Res.string.patch_source_catalog_empty),
                            style = MorpheTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                else -> {
                    val listState = rememberLazyListState()
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize().padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            appGroups.forEach { group ->
                                val expanded = expandedApps[group.packageName] ?: searchQuery.isNotBlank()
                                item(key = "app:${group.packageName}") {
                                    CatalogAppHeader(
                                        group = group,
                                        expanded = expanded,
                                        httpClient = httpClient,
                                        onClick = { expandedApps[group.packageName] = !expanded },
                                    )
                                }
                                if (expanded) {
                                    items(group.bundles, key = { "${group.packageName}:${it.source}:${it.repo}" }) { bundle ->
                                        CatalogBundleItem(
                                            bundle = bundle,
                                            store = catalog?.store ?: emptyMap(),
                                            isAdded = repoKey(bundle.repoUrl) in addedRepos,
                                            httpClient = httpClient,
                                            onAdd = { onAdd(bundle.toPatchSource()) }
                                        )
                                    }
                                }
                            }
                        }
                        VerticalScrollbar(
                            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                            adapter = rememberScrollbarAdapter(listState),
                            style = MorpheScrollbarStyle()
                        )
                    }
                }
            }
        }
    }
}

private val CatalogBundle.sourceType: PatchSourceType
    get() = if (source.equals("gitlab", ignoreCase = true)) PatchSourceType.GITLAB else PatchSourceType.GITHUB

private val CatalogBundle.repoUrl: String
    get() = if (sourceType == PatchSourceType.GITLAB) "https://gitlab.com/$repo" else "https://github.com/$repo"

private fun CatalogBundle.toPatchSource() = PatchSource(
    id = UUID.randomUUID().toString(),
    name = name.ifBlank { repo },
    type = sourceType,
    url = repoUrl,
    deletable = true,
    enabled = true,
    usePreRelease = false,
)

/** Host and repository of [url], to tell whether a catalog entry is already among the sources. */
private fun repoKey(url: String?): String? =
    url?.let(RemotePatchSourceFactory::parse)?.let { "${it.provider}:${it.repoPath.lowercase()}" }

@Composable
private fun CatalogAppHeader(
    group: CatalogAppGroup,
    expanded: Boolean,
    httpClient: HttpClient,
    onClick: () -> Unit,
) {
    var iconBitmap by remember(group.packageName, group.iconUrl) {
        mutableStateOf<ImageBitmap?>(group.iconUrl?.let(AvatarLoader::cachedAvatar))
    }
    LaunchedEffect(group.packageName, group.iconUrl) {
        if (iconBitmap == null) {
            val remoteIcon = group.iconUrl?.let { AvatarLoader.loadAvatar(it, httpClient) }
            iconBitmap = remoteIcon ?: group.packageName?.let { pkg ->
                AppIconLoader.savedIcon(pkg) ?: AppIconLoader.keptPlayStoreIcon(pkg)
            }
        }
    }

    Surface(
        onClick = onClick,
        shape = MorpheTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val bitmap = iconBitmap
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp).clip(MorpheTheme.shapes.small),
                )
            } else {
                MorpheAppAvatar(
                    name = group.name.ifBlank { stringResource(Res.string.patch_source_catalog_other_apps) },
                    size = MorpheAvatarSize.MEDIUM,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = group.name.ifBlank { stringResource(Res.string.patch_source_catalog_other_apps) },
                    style = MorpheTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                group.packageName?.let { packageName ->
                    Text(
                        text = packageName,
                        style = MorpheTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = stringResource(Res.string.patch_source_catalog_sources_count, group.bundles.size),
                    style = MorpheTheme.typography.labelSmall,
                    color = MorpheTheme.colors.primary,
                )
            }
            Icon(
                imageVector = MorpheIcons.ExpandMore,
                contentDescription = stringResource(if (expanded) Res.string.collapse else Res.string.expand),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp).rotate(if (expanded) 180f else 0f),
            )
        }
    }
}

@Composable
private fun CatalogBundleItem(
    bundle: CatalogBundle,
    store: Map<String, CatalogStoreApp>,
    isAdded: Boolean,
    httpClient: HttpClient,
    onAdd: () -> Unit,
) {
    val iconUrl = bundle.avatarUrl ?: bundle.bundleIconUrl
    var avatarBitmap by remember(iconUrl) { mutableStateOf<ImageBitmap?>(iconUrl?.let(AvatarLoader::cachedAvatar)) }
    LaunchedEffect(iconUrl) {
        if (avatarBitmap == null && !iconUrl.isNullOrBlank()) {
            avatarBitmap = AvatarLoader.loadAvatar(iconUrl, httpClient)
        }
    }

    val shapes = MorpheTheme.shapes
    val colors = MorpheTheme.colors
    val appNames = remember(bundle.targetApps, store) {
        bundle.targetApps.map { store[it]?.name ?: it }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shapes.small)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val bitmap = avatarBitmap
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp).clip(CircleShape)
                )
            } else {
                MorpheAppAvatar(
                    name = bundle.name.ifBlank { bundle.repo },
                    size = MorpheAvatarSize.MEDIUM,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = bundle.name.ifBlank { bundle.repo },
                        style = MorpheTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (bundle.stars > 0) {
                        Text(
                            text = "★ ${bundle.stars}",
                            style = MorpheTheme.typography.labelSmall,
                            color = colors.warning,
                        )
                    }
                    if (bundle.patchCount > 0) {
                        Text(
                            text = stringResource(Res.string.patch_source_catalog_patches_count, bundle.patchCount),
                            style = MorpheTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                val repoLabel = if (!bundle.author.isNullOrBlank()) {
                    "${bundle.repo} · ${bundle.author}"
                } else {
                    bundle.repo
                }
                Text(
                    text = repoLabel,
                    style = MorpheTheme.typography.labelSmall,
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (appNames.isNotEmpty()) {
                    val appsDisplay = if (appNames.size > 3) {
                        appNames.take(3).joinToString(", ") + " +${appNames.size - 3}"
                    } else {
                        appNames.joinToString(", ")
                    }
                    Text(
                        text = stringResource(Res.string.patch_source_catalog_apps_label, appsDisplay),
                        style = MorpheTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (!bundle.repoDescription.isNullOrBlank()) {
                    Text(
                        text = bundle.repoDescription,
                        style = MorpheTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (isAdded) {
                MorpheChoiceChip(
                    text = stringResource(Res.string.patch_source_catalog_added),
                    active = true,
                    icon = MorpheIcons.Check,
                    onClick = {},
                )
            } else {
                MorpheButton(
                    label = stringResource(Res.string.patch_source_catalog_add),
                    variant = MorpheButtonVariant.PRIMARY,
                    size = MorpheButtonSize.COMPACT,
                    onClick = onAdd,
                )
            }
        }
    }
}
