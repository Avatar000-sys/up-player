package com.example.ui.welcome

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.RecentVideoEntity
import com.example.data.RecentVideoRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class VideoFilter {
    ALL,
    FAVORITES,
    WATCH_LATER,
    UNFINISHED,
    WATCHED,
}

enum class VideoSortOption {
    RECENT,
    NAME,
    DATE,
    DURATION,
    PROGRESS,
    MOST_PLAYED,
}

data class VideoLibraryStats(
    val videoCount: Int = 0,
    val totalDurationMs: Long = 0L,
    val unfinishedCount: Int = 0,
    val favoritesCount: Int = 0,
    val watchLaterCount: Int = 0,
    val watchedCount: Int = 0,
) {
    companion object {
        fun from(videos: List<RecentVideoEntity>): VideoLibraryStats = VideoLibraryStats(
            videoCount = videos.size,
            totalDurationMs = videos.sumOf { it.durationMs.coerceAtLeast(0L) },
            unfinishedCount = videos.count { it.shouldOfferResume },
            favoritesCount = videos.count { it.isFavorite },
            watchLaterCount = videos.count { it.isWatchLater },
            watchedCount = videos.count { it.isFinished },
        )
    }
}

object VideoLibrarySorter {
    fun filterAndSort(
        videos: List<RecentVideoEntity>,
        query: String,
        filter: VideoFilter,
        sortOption: VideoSortOption,
    ): List<RecentVideoEntity> {
        val q = query.trim().lowercase()
        val filtered = videos.filter { video ->
            val matchesQuery = q.isEmpty() || video.displayName.lowercase().contains(q)
            val matchesFilter = when (filter) {
                VideoFilter.ALL -> true
                VideoFilter.FAVORITES -> video.isFavorite
                VideoFilter.WATCH_LATER -> video.isWatchLater
                VideoFilter.UNFINISHED -> video.shouldOfferResume
                VideoFilter.WATCHED -> video.isFinished
            }
            matchesQuery && matchesFilter
        }
        return when (sortOption) {
            VideoSortOption.RECENT -> filtered.sortedWith(
                compareByDescending<RecentVideoEntity> { it.lastPlayedAt }
                    .thenByDescending { it.addedAt }
            )
            VideoSortOption.NAME -> filtered.sortedBy { it.displayName.lowercase() }
            VideoSortOption.DATE -> filtered.sortedByDescending { it.addedAt }
            VideoSortOption.DURATION -> filtered.sortedByDescending { it.durationMs }
            VideoSortOption.PROGRESS -> filtered.sortedWith(
                compareByDescending<RecentVideoEntity> { it.progressFraction }
                    .thenByDescending { it.lastPlayedAt }
            )
            VideoSortOption.MOST_PLAYED -> filtered.sortedWith(
                compareByDescending<RecentVideoEntity> { it.playCount }
                    .thenByDescending { it.lastPlayedAt }
            )
        }
    }
}

sealed interface VideoFeedback {
    data class FavoriteUpdated(val isFavorite: Boolean) : VideoFeedback
    data class WatchLaterUpdated(val isWatchLater: Boolean) : VideoFeedback
    data object MarkedWatched : VideoFeedback
    data object ProgressReset : VideoFeedback
    data class ClearedWatched(val count: Int) : VideoFeedback
}

class WelcomeViewModel(
    private val recentVideoRepository: RecentVideoRepository,
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _filter = MutableStateFlow(VideoFilter.ALL)
    val filter: StateFlow<VideoFilter> = _filter.asStateFlow()

    private val _sortOption = MutableStateFlow(VideoSortOption.RECENT)
    val sortOption: StateFlow<VideoSortOption> = _sortOption.asStateFlow()

    private val _feedback = MutableSharedFlow<VideoFeedback>()
    val feedback: SharedFlow<VideoFeedback> = _feedback.asSharedFlow()

    val recentVideos: StateFlow<List<RecentVideoEntity>> = recentVideoRepository.recentVideos
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val libraryStats: StateFlow<VideoLibraryStats> = recentVideos.map {
        VideoLibraryStats.from(it)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = VideoLibraryStats(),
    )

    val filteredVideos: StateFlow<List<RecentVideoEntity>> = combine(
        recentVideos,
        _searchQuery,
        _filter,
        _sortOption,
    ) { videos, query, filter, sort ->
        VideoLibrarySorter.filterAndSort(videos, query, filter, sort)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun setFilter(filter: VideoFilter) {
        _filter.value = filter
    }

    fun setSortOption(option: VideoSortOption) {
        _sortOption.value = option
    }

    fun resetFiltersAndSort() {
        _searchQuery.value = ""
        _filter.value = VideoFilter.ALL
        _sortOption.value = VideoSortOption.RECENT
    }

    fun nextUnfinishedVideo(): RecentVideoEntity? =
        recentVideos.value
            .filter { it.shouldOfferResume }
            .maxByOrNull { it.lastPlayedAt }

    fun toggleFavorite(video: RecentVideoEntity) {
        val next = !video.isFavorite
        viewModelScope.launch {
            recentVideoRepository.setFavorite(video.uri, next)
            _feedback.emit(VideoFeedback.FavoriteUpdated(next))
        }
    }

    fun toggleWatchLater(video: RecentVideoEntity) {
        val next = !video.isWatchLater
        viewModelScope.launch {
            recentVideoRepository.setWatchLater(video.uri, next)
            _feedback.emit(VideoFeedback.WatchLaterUpdated(next))
        }
    }

    fun markAsWatched(video: RecentVideoEntity) {
        viewModelScope.launch {
            recentVideoRepository.markAsWatched(video.uri)
            _feedback.emit(VideoFeedback.MarkedWatched)
        }
    }

    fun resetProgress(video: RecentVideoEntity) {
        viewModelScope.launch {
            recentVideoRepository.resetProgress(video.uri)
            _feedback.emit(VideoFeedback.ProgressReset)
        }
    }

    fun playFromStart(uri: String, onReady: (String) -> Unit) {
        viewModelScope.launch {
            recentVideoRepository.resetProgress(uri)
            onReady(uri)
        }
    }

    fun clearWatched() {
        viewModelScope.launch {
            val count = recentVideoRepository.clearWatched(recentVideos.value)
            if (count > 0) {
                _feedback.emit(VideoFeedback.ClearedWatched(count))
            }
        }
    }

    fun importMultipleVideos(uris: List<android.net.Uri>, onComplete: (List<String>) -> Unit) {
        viewModelScope.launch {
            val added = recentVideoRepository.addMultipleVideos(uris)
            if (added.isNotEmpty()) {
                onComplete(added.map { it.uri })
            }
        }
    }

    fun removeRecent(uri: String) {
        viewModelScope.launch {
            recentVideoRepository.removeRecent(uri)
        }
    }

    fun ensureThumbnails(items: List<RecentVideoEntity>) {
        viewModelScope.launch {
            items.forEach { item ->
                if (item.thumbnailPath == null) {
                    recentVideoRepository.ensureThumbnail(item.uri)
                }
            }
        }
    }

    class Factory(
        private val recentVideoRepository: RecentVideoRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WelcomeViewModel(recentVideoRepository) as T
        }
    }
}
