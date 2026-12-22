package com.mewori.app.feature.search

import android.content.Context
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mewori.app.R
import com.mewori.app.core.util.AppLocaleManager
import com.mewori.app.core.util.LunarHijriDate
import com.mewori.app.core.util.MeworiDateFormatter
import com.mewori.app.core.util.SolarHijriDate
import com.mewori.app.data.local.datastore.CalendarSystem
import com.mewori.app.data.local.db.dao.DailyPageDao
import com.mewori.app.data.local.db.dao.DiaryEntryDao
import com.mewori.app.data.local.db.dao.DiaryExtraPageDao
import com.mewori.app.data.local.db.dao.ExtraPageDao
import com.mewori.app.data.local.db.dao.ExtraPageSearchRow
import com.mewori.app.data.local.db.dao.MediaAttachmentDao
import com.mewori.app.data.local.db.dao.SpecialDayDao
import com.mewori.app.data.local.db.dao.TaskDao
import com.mewori.app.data.local.db.dao.VoiceNoteDao
import com.mewori.app.data.repository.SpecialDayRepositoryImpl
import com.mewori.app.domain.model.DailyMood
import com.mewori.app.domain.model.MediaType
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

enum class SearchResultType {
    DIARY,
    NOTE,
    TASK,
    EVENT,
    MEDIA,
    VOICE,
}

enum class SearchCategoryFilter(@StringRes val labelRes: Int) {
    ALL(R.string.search_filter_all),
    DIARY(R.string.search_filter_diary),
    NOTES(R.string.search_filter_notes),
    TASKS(R.string.search_filter_tasks),
    EVENTS(R.string.search_filter_events),
    MEDIA(R.string.search_filter_media),
}

data class SearchResultItem(
    val key: String,
    val epochDay: Long,
    val type: SearchResultType,
    val title: String,
    val snippet: String,
    val thumbnailPath: String? = null,
    val openInDiary: Boolean = false,
    val isVideo: Boolean = false,
)

data class SearchUiState(
    val query: String = "",
    val selectedTag: String? = null,
    val selectedCategory: SearchCategoryFilter = SearchCategoryFilter.ALL,
    val availableTags: List<String> = emptyList(),
    val results: List<SearchResultItem> = emptyList(),
    val isSearching: Boolean = false,
)

private data class SearchQueryState(
    val query: String,
    val selectedTag: String?,
    val category: SearchCategoryFilter,
)

private data class SearchPagesBundle(
    val pages: List<com.mewori.app.data.local.db.entity.DailyPageEntity>,
    val diaryEntries: List<com.mewori.app.data.local.db.entity.DiaryEntryEntity>,
    val diaryExtraPages: List<com.mewori.app.data.local.db.entity.DiaryExtraPageEntity>,
    val extraPages: List<ExtraPageSearchRow>,
)

private data class SearchDataIndex(
    val localizedContext: Context,
    val locale: Locale,
    val pages: List<com.mewori.app.data.local.db.entity.DailyPageEntity>,
    val diaryEntries: List<com.mewori.app.data.local.db.entity.DiaryEntryEntity>,
    val diaryExtraPages: List<com.mewori.app.data.local.db.entity.DiaryExtraPageEntity>,
    val extraPages: List<ExtraPageSearchRow>,
    val tasks: List<com.mewori.app.data.local.db.entity.TaskEntity>,
    val specialDays: List<com.mewori.app.data.local.db.entity.SpecialDayEntity>,
    val mediaItems: List<com.mewori.app.data.local.db.entity.MediaAttachmentEntity>,
    val voiceNotes: List<com.mewori.app.data.local.db.entity.VoiceNoteEntity>,
    val allTagsByLower: Map<String, String>,
    val availableTags: List<String>,
    val dateTokensByEpochDay: Map<Long, String>,
)

@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    dailyPageDao: DailyPageDao,
    diaryEntryDao: DiaryEntryDao,
    diaryExtraPageDao: DiaryExtraPageDao,
    extraPageDao: ExtraPageDao,
    taskDao: TaskDao,
    specialDayDao: SpecialDayDao,
    mediaAttachmentDao: MediaAttachmentDao,
    voiceNoteDao: VoiceNoteDao,
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val selectedTagFlow = MutableStateFlow<String?>(null)
    private val selectedCategoryFlow = MutableStateFlow(SearchCategoryFilter.ALL)

    private val debouncedQueryFlow = queryFlow.debounce(160L)

    private val searchIndexFlow = combine(
        combine(
            dailyPageDao.observeAll(),
            diaryEntryDao.observeAll(),
            diaryExtraPageDao.observeAll(),
            extraPageDao.observeSearchRows(),
        ) { pages, diaryEntries, diaryExtraPages, extraPages ->
            SearchPagesBundle(pages, diaryEntries, diaryExtraPages, extraPages)
        },
        combine(taskDao.observeAll(), specialDayDao.observeAll(), ::Pair),
        combine(mediaAttachmentDao.observeAll(), voiceNoteDao.observeAll(), ::Pair),
    ) { pagesBundle, (tasks, specialDays), (mediaItems, voiceNotes) ->
        val pages = pagesBundle.pages
        val diaryEntries = pagesBundle.diaryEntries
        val diaryExtraPages = pagesBundle.diaryExtraPages
        val extraPages = pagesBundle.extraPages
        val localizedContext = AppLocaleManager.wrapForWidgets(appContext)
        val locale = localizedContext.resources.configuration.locales.let { list ->
            if (list.isEmpty) Locale.getDefault() else list[0] ?: Locale.getDefault()
        }
        val shortDateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
        val fullDateFmt = DateTimeFormatter.ofPattern("d MMMM yyyy", locale)
        val dotDateFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy")
        val shortDotDateFmt = DateTimeFormatter.ofPattern("d.M.yyyy")

        val distinctEpochDays = HashSet<Long>()
        pages.forEach { distinctEpochDays.add(it.epochDay) }
        diaryEntries.forEach { distinctEpochDays.add(it.epochDay) }
        diaryExtraPages.forEach { distinctEpochDays.add(it.epochDay) }
        extraPages.forEach { distinctEpochDays.add(it.epochDay) }
        tasks.forEach { distinctEpochDays.add(it.epochDay) }
        specialDays.forEach { distinctEpochDays.add(it.epochDay) }
        mediaItems.forEach { distinctEpochDays.add(it.epochDay) }
        voiceNotes.forEach { distinctEpochDays.add(it.epochDay) }

        val dateTokensByEpochDay = HashMap<Long, String>(distinctEpochDays.size)
        distinctEpochDays.forEach { epochDay ->
            val d = LocalDate.ofEpochDay(epochDay)
            val sh = SolarHijriDate.fromLocalDate(d)
            val shFormatted = MeworiDateFormatter.formatFullDate(d, CalendarSystem.SOLAR_HIJRI, locale)
            val lh = LunarHijriDate.fromLocalDate(d)
            val lhFormatted = MeworiDateFormatter.formatFullDate(d, CalendarSystem.LUNAR_HIJRI, locale)
            dateTokensByEpochDay[epochDay] =
                "${d.format(shortDateFmt)} ${d.format(fullDateFmt)} ${d.format(dotDateFmt)} ${d.format(shortDotDateFmt)} $d $shFormatted ${sh.year}/${sh.month}/${sh.day} ${sh.year}-${"%02d".format(Locale.US, sh.month)}-${"%02d".format(Locale.US, sh.day)} $lhFormatted ${lh.year}/${lh.month}/${lh.day} ${lh.year}-${"%02d".format(Locale.US, lh.month)}-${"%02d".format(Locale.US, lh.day)}"
                    .lowercase(locale)
        }

        val allTagsByLower = linkedMapOf<String, String>()
        fun collectTags(text: String) {
            TAG_REGEX.findAll(text).forEach { match ->
                val rawTag = match.value
                allTagsByLower.putIfAbsent(rawTag.lowercase(locale), rawTag)
            }
        }
        pages.forEach { p -> collectTags(p.noteText) }
        diaryEntries.forEach { d ->
            collectTags(d.title)
            collectTags(d.content)
        }
        diaryExtraPages.forEach { dep -> collectTags(dep.content) }
        extraPages.forEach { ep -> collectTags(ep.noteText) }
        tasks.forEach { t ->
            collectTags(t.title)
            collectTags(t.notes)
        }
        specialDays.forEach { s ->
            collectTags(s.title)
            collectTags(SpecialDayRepositoryImpl.mapLegacyCategory(localizedContext, s.category))
        }
        mediaItems.forEach { m -> collectTags(m.caption) }
        voiceNotes.forEach { v -> collectTags(v.title) }

        SearchDataIndex(
            localizedContext = localizedContext,
            locale = locale,
            pages = pages,
            diaryEntries = diaryEntries,
            diaryExtraPages = diaryExtraPages,
            extraPages = extraPages,
            tasks = tasks,
            specialDays = specialDays,
            mediaItems = mediaItems,
            voiceNotes = voiceNotes,
            allTagsByLower = allTagsByLower,
            availableTags = allTagsByLower.values.sortedBy { it.lowercase(locale) },
            dateTokensByEpochDay = dateTokensByEpochDay,
        )
    }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<SearchUiState> = combine(
        combine(debouncedQueryFlow, selectedTagFlow, selectedCategoryFlow, ::SearchQueryState),
        searchIndexFlow,
    ) { queryState, index ->
        val pages = index.pages
        val diaryEntries = index.diaryEntries
        val diaryExtraPages = index.diaryExtraPages
        val extraPages = index.extraPages
        val tasks = index.tasks
        val specialDays = index.specialDays
        val mediaItems = index.mediaItems
        val voiceNotes = index.voiceNotes
        val localizedContext = index.localizedContext
        val locale = index.locale
        val allTagsByLower = index.allTagsByLower

        val needle = queryState.query.trim().lowercase(locale)
        val selectedLower = queryState.selectedTag?.lowercase(locale)
        val activeTag = selectedLower?.let { allTagsByLower[it] }
        val activeTagLower = activeTag?.lowercase(locale)
        val category = queryState.category
        val hasCriteria = needle.isNotEmpty() || activeTag != null || category != SearchCategoryFilter.ALL

        val results = mutableListOf<SearchResultItem>()
        if (hasCriteria) {
            fun matches(text: String, epochDay: Long): Boolean {
                val queryMatch = needle.isEmpty() ||
                    text.lowercase(locale).contains(needle) ||
                    index.dateTokensByEpochDay[epochDay].orEmpty().contains(needle)
                val tagMatch = activeTagLower == null ||
                    matchesHashtag(text, activeTagLower, locale)
                return queryMatch && tagMatch
            }

            if (category == SearchCategoryFilter.ALL || category == SearchCategoryFilter.DIARY) {
                diaryEntries.forEach { d ->
                    val mood = DailyMood.fromId(d.mood)
                    val moodLabel = mood?.let { "${it.emoji} ${localizedContext.getString(it.labelRes)}" }.orEmpty()
                    val combined = "${d.title} ${d.content} $moodLabel"
                    if ((combined.isNotBlank() || mood != null) && matches(combined, d.epochDay)) {
                        val title = d.title.ifBlank {
                            d.content.lineSequence().firstOrNull { it.isNotBlank() }?.take(60)
                                ?: moodLabel
                        }
                        val snippet = d.content.trim().take(120).ifBlank {
                            if (d.title.isNotBlank()) moodLabel else ""
                        }
                        results += SearchResultItem(
                            key = "diary_${d.epochDay}",
                            epochDay = d.epochDay,
                            type = SearchResultType.DIARY,
                            title = title,
                            snippet = snippet,
                            openInDiary = true,
                        )
                    }
                }
                diaryExtraPages.forEach { dep ->
                    if (dep.content.isNotBlank() && matches(dep.content, dep.epochDay)) {
                        results += SearchResultItem(
                            key = "diary_extra_${dep.id}",
                            epochDay = dep.epochDay,
                            type = SearchResultType.DIARY,
                            title = dep.content.lineSequence().firstOrNull { it.isNotBlank() }?.take(60) ?: "",
                            snippet = dep.content.trim().take(120),
                            openInDiary = true,
                        )
                    }
                }
            }

            if (category == SearchCategoryFilter.ALL || category == SearchCategoryFilter.NOTES) {
                pages.forEach { p ->
                    if (p.noteText.isNotBlank() && matches(p.noteText, p.epochDay)) {
                        results += SearchResultItem(
                            key = "page_${p.epochDay}",
                            epochDay = p.epochDay,
                            type = SearchResultType.NOTE,
                            title = p.noteText.lineSequence().firstOrNull { it.isNotBlank() }?.take(60) ?: "",
                            snippet = p.noteText.trim().take(120),
                        )
                    }
                }

                extraPages.forEach { ep ->
                    if (ep.noteText.isNotBlank() && matches(ep.noteText, ep.epochDay)) {
                        results += mapExtraPageSearchRow(ep)
                    }
                }
            }

            if (category == SearchCategoryFilter.ALL || category == SearchCategoryFilter.TASKS) {
                tasks.forEach { t ->
                    val combined = "${t.title} ${t.notes}"
                    if (matches(combined, t.epochDay)) {
                        results += SearchResultItem(
                            key = "task_${t.id}",
                            epochDay = t.epochDay,
                            type = SearchResultType.TASK,
                            title = t.title,
                            snippet = t.notes.ifBlank { t.title },
                        )
                    }
                }
            }

            if (category == SearchCategoryFilter.ALL || category == SearchCategoryFilter.EVENTS) {
                specialDays.forEach { s ->
                    val localizedCategory = SpecialDayRepositoryImpl.mapLegacyCategory(localizedContext, s.category)
                    val combined = "${s.title} $localizedCategory"
                    if (matches(combined, s.epochDay)) {
                        results += SearchResultItem(
                            key = "event_${s.id}",
                            epochDay = s.epochDay,
                            type = SearchResultType.EVENT,
                            title = s.title,
                            snippet = localizedCategory,
                        )
                    }
                }
            }

            if (category == SearchCategoryFilter.ALL || category == SearchCategoryFilter.MEDIA) {
                mediaItems.forEach { m ->
                    val hasTextFilter = needle.isNotEmpty() || activeTag != null
                    val shouldInclude = if (hasTextFilter) {
                        matches(m.caption, m.epochDay)
                    } else {
                        true
                    }
                    if (shouldInclude) {
                        val isVideo = MediaType.fromRaw(m.mediaType) == MediaType.VIDEO
                        results += SearchResultItem(
                            key = "media_${m.id}",
                            epochDay = m.epochDay,
                            type = SearchResultType.MEDIA,
                            title = m.caption,
                            snippet = "",
                            thumbnailPath = if (isVideo) m.thumbnailPath else m.filePath,
                            openInDiary = m.pageIndex < 0,
                            isVideo = isVideo,
                        )
                    }
                }

                voiceNotes.forEach { v ->
                    if (matches(v.title, v.epochDay)) {
                        results += SearchResultItem(
                            key = "voice_${v.id}",
                            epochDay = v.epochDay,
                            type = SearchResultType.VOICE,
                            title = v.title,
                            snippet = "",
                            openInDiary = v.pageIndex < 0,
                        )
                    }
                }
            }
        }

        SearchUiState(
            query = queryState.query,
            selectedTag = activeTag,
            selectedCategory = category,
            availableTags = index.availableTags,
            results = results.sortedByDescending { it.epochDay },
            isSearching = false,
        )
    }.flowOn(Dispatchers.Default).combine(queryFlow) { state, liveQuery ->
        state.copy(
            query = liveQuery,
            isSearching = liveQuery.trim() != state.query.trim(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SearchUiState(),
    )

    fun onQueryChange(newQuery: String) {
        queryFlow.value = newQuery
    }

    fun onToggleTag(tag: String) {
        selectedTagFlow.value = if (selectedTagFlow.value == tag) null else tag
    }

    fun onSelectCategory(category: SearchCategoryFilter) {
        selectedCategoryFlow.value = category
    }

    companion object {
        internal val TAG_REGEX = Regex("""#[\p{L}\p{M}\p{N}_]+""")

        internal fun matchesHashtag(text: String, activeTagLower: String, locale: Locale): Boolean {
            return TAG_REGEX.findAll(text).any { it.value.lowercase(locale) == activeTagLower }
        }

        internal fun mapExtraPageSearchRow(row: ExtraPageSearchRow): SearchResultItem {
            return SearchResultItem(
                key = "extra_${row.id}",
                epochDay = row.epochDay,
                type = SearchResultType.NOTE,
                title = row.noteText.lineSequence().firstOrNull { it.isNotBlank() }?.take(60) ?: "",
                snippet = row.noteText.trim().take(120),
            )
        }
    }
}
