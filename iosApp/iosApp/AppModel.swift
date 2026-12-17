import SwiftUI
import ComposeApp

/// SwiftUI state over the shared Kotlin data layer (`BookAwardsModel`).
@MainActor
final class AppModel: ObservableObject {
    static let allAwards: [Award] = [.booker, .pulitzer, .nationalBookAward]
    static let readingStatuses: [ReadingStatus] = [.wantToRead, .reading, .read]
    static let showStatuses: [ShowStatus] = [.wantToSee, .booked, .seen]

    @Published private(set) var nominations: [Nomination]?
    @Published private(set) var readingStatuses: [String: ReadingStatus] = [:]
    @Published var selectedAwards = Set(AppModel.allAwards)
    @Published var winnersOnly = false
    @Published private(set) var remindersOn: Bool
    @Published private(set) var toast: String?

    @Published private(set) var shows: [Show]? {
        didSet { rescheduleShowReminders() }
    }
    @Published private(set) var showStatuses: [String: ShowStatus] = [:] {
        didSet { rescheduleShowReminders() }
    }
    /// Venues turned off in the filter. Hidden rather than shown, so a venue new to the data appears by itself.
    @Published var hiddenVenues = Set<String>()
    /// Off by default: every show is listed, with the curated picks tagged.
    @Published var likelyToWatchOnly = false
    @Published private(set) var showRemindersOn: Bool
    /// The launch check's "N new shows", held until the Theatre tab is on screen rather than shown over Home.
    @Published private(set) var pendingShowsMessage: String?

    private let shared = BookAwardsModel()
    private var subscriptions: [Subscription] = []
    private var dayChangeObserver: NSObjectProtocol?

    init() {
        remindersOn = shared.remindersEnabled
        showRemindersOn = shared.showRemindersEnabled
        subscriptions.append(shared.observeNominations { [weak self] in self?.nominations = $0 })
        subscriptions.append(shared.observeReadingStatuses { [weak self] in self?.readingStatuses = $0 })
        if theatreEnabled {
            subscriptions.append(shared.observeShows { [weak self] in self?.shows = $0 })
            subscriptions.append(shared.observeShowStatuses { [weak self] in self?.showStatuses = $0 })
            // Sections and date labels depend on today's date; redraw when it changes with the app open.
            dayChangeObserver = NotificationCenter.default.addObserver(forName: .NSCalendarDayChanged, object: nil, queue: .main) { [weak self] _ in
                Task { @MainActor in self?.objectWillChange.send() }
            }
        }
    }

    deinit {
        subscriptions.forEach { $0.cancel() }
        if let dayChangeObserver { NotificationCenter.default.removeObserver(dayChangeObserver) }
    }

    var homeYears: [YearGroup] {
        guard let nominations else { return [] }
        return shared.homeYears(all: nominations, awards: selectedAwards, winnersOnly: winnersOnly)
    }

    var libraryShelves: [YearGroup] {
        guard let nominations else { return [] }
        return shared.libraryShelves(all: nominations, awards: selectedAwards, winnersOnly: winnersOnly)
    }

    func nominations(for book: Nomination) -> [Nomination] {
        shared.nominationsForBook(all: nominations ?? [], nomination: book)
    }

    func otherBooks(by book: Nomination) -> [Nomination] {
        shared.otherBooksByAuthor(all: nominations ?? [], nomination: book)
    }

    func readingStatus(of book: Nomination) -> ReadingStatus? {
        readingStatuses[book.bookKey]
    }

    func setReadingStatus(_ status: ReadingStatus?, for book: Nomination) {
        shared.setReadingStatus(nomination: book, status: status)
    }

    func start() async {
        if let message = try? await shared.start() { show(message) }
        if theatreEnabled, let message = try? await shared.startShows() { pendingShowsMessage = message }
    }

    // MARK: Theatre

    /// The theatreEnabled feature flag, set when the app is built.
    var theatreEnabled: Bool { shared.theatreEnabled }

    var theatreSections: [ShowGroup] {
        guard let shows else { return [] }
        return shared.theatreSections(all: shows, likelyToWatchOnly: likelyToWatchOnly, hiddenVenues: hiddenVenues)
    }

    var theatreVenues: [String] {
        shared.theatreVenues(all: shows ?? [])
    }

    func dateLabel(_ show: Show) -> String {
        shared.dateLabel(show: show)
    }

    func status(of show: Show) -> ShowStatus? {
        showStatuses[show.id]
    }

    func setStatus(_ status: ShowStatus?, for show: Show) {
        shared.setShowStatus(show: show, status: status)
    }

    func showPendingShowsMessage() {
        guard let message = pendingShowsMessage else { return }
        pendingShowsMessage = nil
        show(message)
    }

    var showFiltersActive: Bool { likelyToWatchOnly || !hiddenVenues.isEmpty }

    func clearShowFilters() {
        likelyToWatchOnly = false
        hiddenVenues = []
    }

    func refreshShows() async {
        if let message = try? await shared.refreshShows() { show(message) }
    }

    func toggleShowReminders() async {
        guard let message = try? await shared.toggleShowReminders(all: shows ?? [], statuses: showStatuses) else { return }
        showRemindersOn = shared.showRemindersEnabled
        show(message)
    }

    private func rescheduleShowReminders() {
        guard let shows else { return }
        shared.rescheduleShowReminders(all: shows, statuses: showStatuses)
    }

    func refresh() async {
        if let message = try? await shared.refresh() { show(message) }
    }

    func toggleReminders() async {
        guard let message = try? await shared.toggleReminders() else { return }
        remindersOn = shared.remindersEnabled
        show(message)
    }

    func lookUp(_ book: Nomination) async -> BookInfo? {
        (try? await shared.lookUpBook(nomination: book)) ?? nil
    }

    private func show(_ message: String) {
        withAnimation { toast = message }
        Task {
            try? await Task.sleep(for: .seconds(3))
            if toast == message { withAnimation { toast = nil } }
        }
    }
}
