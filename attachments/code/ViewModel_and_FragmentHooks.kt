class IssueEditorViewModel(
    private val state: SavedStateHandle,
    private val repo: IssueRepository,
    private val scheduleSync: () -> Unit
) : ViewModel() {

    var title: String
        get() = state["title"] ?: ""
        set(v) { state["title"] = v }

    var description: String
        get() = state["description"] ?: ""
        set(v) { state["description"] = v }

    fun restoreDraftIfEmpty() = viewModelScope.launch {
        if (title.isBlank() && description.isBlank()) {
            repo.loadDraft()?.let { title = it.title; description = it.description }
        }
    }

    fun saveDraft() = viewModelScope.launch { repo.saveDraft(title, description) }

    fun submit(priority: Priority) = viewModelScope.launch {
        repo.create(title, description, priority)
        repo.clearDraft()
        title = ""; description = ""
        scheduleSync()
    }
}

// In the editor Fragment
override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
    super.onViewCreated(view, savedInstanceState)
    viewModel.restoreDraftIfEmpty()
}

override fun onPause() {
    super.onPause()
    viewModel.saveDraft()   // survives navigation away and process death
}