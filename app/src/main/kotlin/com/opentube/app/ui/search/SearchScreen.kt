package com.opentube.app.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.opentube.app.data.model.SearchResultItem
import com.opentube.app.data.model.VideoSummary
import com.opentube.app.data.network.SearchFilter
import com.opentube.app.ui.components.CompactVideoRow
import com.opentube.app.ui.components.FormatUtils
import com.opentube.app.ui.theme.CrimsonRed

@Composable
fun SearchScreen(
  viewModel: SearchViewModel,
  onVideoClick: (VideoSummary) -> Unit,
  onChannelClick: (channelUrl: String, channelName: String) -> Unit,
  onPlaylistClick: (playlistUrl: String, playlistName: String) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val keyboardController = LocalSoftwareKeyboardController.current
  val focusManager = LocalFocusManager.current
  // Hide the keyboard and drop the field's focus outline once a search is submitted.
  fun dismissKeyboard() {
    keyboardController?.hide()
    focusManager.clearFocus()
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .statusBarsPadding(),
  ) {
    OutlinedTextField(
      value = uiState.query,
      onValueChange = viewModel::onQueryChange,
      placeholder = { Text("Search YouTube…") },
      leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
      trailingIcon = {
        if (uiState.query.isNotEmpty()) {
          IconButton(onClick = { viewModel.onQueryChange("") }) {
            Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
          }
        }
      },
      singleLine = true,
      shape = RoundedCornerShape(24.dp),
      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
      keyboardActions = KeyboardActions(
        onSearch = {
          dismissKeyboard()
          viewModel.submitSearch()
        },
      ),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 10.dp)
        .testTag("search_input"),
    )

    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp),
    ) {
      SearchFilter.entries.forEach { filter ->
        FilterChip(
          selected = uiState.activeFilter == filter,
          onClick = { viewModel.selectFilter(filter) },
          label = { Text(filter.label) },
        )
      }
    }

    when {
      uiState.isLoading -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(color = CrimsonRed)
        }
      }

      // Suggestions while typing a new query, even if older results exist underneath.
      uiState.suggestions.isNotEmpty() && (!uiState.hasSearched || uiState.isEditingNewQuery) -> {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
          items(uiState.suggestions) { suggestion ->
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  dismissKeyboard()
                  viewModel.submitSearch(suggestion)
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(12.dp))
              Text(
                text = suggestion,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
              )
              Icon(
                imageVector = Icons.Rounded.NorthWest,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }

      // Empty box: recent searches, rather than stale results under a blank query.
      !uiState.hasSearched || uiState.query.isBlank() -> {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(vertical = 8.dp),
        ) {
          if (uiState.recentQueries.isNotEmpty()) {
            item {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 4.dp),
              ) {
                Text(
                  text = "Recent searches",
                  style = MaterialTheme.typography.titleSmall,
                  modifier = Modifier.weight(1f),
                )
                TextButton(onClick = viewModel::clearHistory) {
                  Text("Clear")
                }
              }
            }
            items(uiState.recentQueries) { recent ->
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    dismissKeyboard()
                    viewModel.submitSearch(recent)
                  }
                  .padding(horizontal = 16.dp, vertical = 10.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.History,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                  text = recent,
                  style = MaterialTheme.typography.bodyLarge,
                  modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { viewModel.deleteRecentQuery(recent) }) {
                  Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove query",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          } else {
            item {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(32.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = "Search videos, channels, or playlists.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                )
              }
            }
          }
        }
      }

      uiState.errorMessage != null -> {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              text = uiState.errorMessage.orEmpty(),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(onClick = { viewModel.submitSearch() }) {
              Text("Retry Search")
            }
          }
        }
      }

      uiState.results.isEmpty() -> {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "No results found for \"${uiState.query}\"",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }
      }

      else -> {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .testTag("search_results_list"),
          contentPadding = PaddingValues(vertical = 8.dp),
        ) {
          items(
            items = uiState.results,
            key = { it.key },
          ) { item ->
            when (item) {
              is SearchResultItem.Video -> {
                CompactVideoRow(
                  video = item.video,
                  isDownloaded = uiState.downloadedIds.contains(item.video.id),
                  onClick = { onVideoClick(item.video) },
                )
              }

              is SearchResultItem.Channel -> {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onChannelClick(item.url, item.name) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                  AsyncImage(
                    model = item.avatarUrl,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                      .size(56.dp)
                      .clip(CircleShape)
                      .background(MaterialTheme.colorScheme.surfaceVariant),
                  )
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = item.name,
                      style = MaterialTheme.typography.titleSmall,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    val subs = FormatUtils.formatSubscriberCount(item.subscriberCount)
                    if (subs.isNotBlank()) {
                      Text(
                        text = subs,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    if (item.description.isNotBlank()) {
                      Text(
                        text = item.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }
              }

              is SearchResultItem.Playlist -> {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPlaylistClick(item.url, item.name) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                  Box(
                    modifier = Modifier
                      .width(148.dp)
                      .aspectRatio(16f / 9f)
                      .clip(RoundedCornerShape(8.dp))
                      .background(MaterialTheme.colorScheme.surfaceVariant),
                  ) {
                    AsyncImage(
                      model = item.thumbnailUrl,
                      contentDescription = item.name,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.matchParentSize(),
                    )
                    Box(
                      contentAlignment = Alignment.Center,
                      modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                      Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                          imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                          contentDescription = null,
                          modifier = Modifier.size(14.dp),
                        )
                        if (item.streamCount > 0) {
                          Text(
                            text = "${item.streamCount}",
                            style = MaterialTheme.typography.labelSmall,
                          )
                        }
                      }
                    }
                  }
                  Spacer(modifier = Modifier.width(10.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = item.name,
                      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                    if (item.uploaderName.isNotBlank()) {
                      Text(
                        text = "Playlist · ${item.uploaderName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                }
              }
            }
          }

          if (uiState.hasMore) {
            item {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(16.dp),
              ) {
                if (uiState.isLoadingMore) {
                  CircularProgressIndicator(modifier = Modifier.size(28.dp), color = CrimsonRed)
                } else {
                  OutlinedButton(onClick = viewModel::loadMore) {
                    Text("Load more results")
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
