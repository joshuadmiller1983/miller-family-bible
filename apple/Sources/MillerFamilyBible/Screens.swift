import SwiftUI
import MillerBibleCore
import UniformTypeIdentifiers
import AVFoundation

struct HomeView: View {
    @EnvironmentObject var model: AppModel
    @Binding var path: [Route]

    var body: some View {
        let day = Calendar.current.ordinality(of: .day, in: .year, for: Date()) ?? 1
        let votd = VerseOfTheDay.reference(dayOfYear: day)
        VStack(spacing: 16) {
            Button {
                path.append(.reader(votd.0, votd.1, votd.2))
            } label: {
                VStack {
                    Text(model.library.verse(translation: "mft", book: votd.0, chapter: votd.1, verse: votd.2))
                        .font(.title3.italic())
                        .multilineTextAlignment(.center)
                    Text(BibleBooks.book(votd.0).cite(votd.1, votd.2))
                        .foregroundStyle(.secondary)
                }
            }
            .buttonStyle(.plain)
            homeButton("Read") { path.append(.read) }
            homeButton("Listen") { path.append(.listen) }
            homeButton("More") { path.append(.more) }
            Spacer()
            Text("The Miller Family Bible")
                .font(.title2)
                .foregroundStyle(Color(red: 0.88, green: 0.69, blue: 0.40))
        }
        .padding(28)
    }

    private func homeButton(_ title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title).font(.title2).frame(maxWidth: .infinity)
        }
        .buttonStyle(.borderedProminent)
    }
}

struct BookListView: View {
    @EnvironmentObject var model: AppModel
    let listen: Bool
    @Binding var path: [Route]
    @State private var openBook: Int?
    @State private var pending: ScripturePlace?
    @State private var languageAsk = false

    var body: some View {
        List {
            ForEach(BibleBooks.all) { book in
                VStack(alignment: .leading) {
                    Button(book.name) { openBook = openBook == book.id ? nil : book.id }
                        .font(.title3)
                    if openBook == book.id {
                        ForEach(1...book.chapters, id: \.self) { chapter in
                            Button(ChapterWords.chapter(chapter)) {
                                pending = ScripturePlace(bookId: book.id, chapter: chapter)
                            }
                        }
                    }
                }
            }
        }
        .navigationTitle(listen ? "Listen" : "Read")
        .sheet(item: Binding(get: { pending.map { PeekItem(place: $0) } }, set: { pending = $0?.place })) { item in
            VerseStartSheet(place: item.place) { verse in
                pending = nil
                if listen {
                    pending = ScripturePlace(bookId: item.place.bookId, chapter: item.place.chapter, verse: verse)
                    languageAsk = true
                } else {
                    path.append(.reader(item.place.bookId, item.place.chapter, verse))
                }
            }
        }
        .alert("Listen in", isPresented: $languageAsk) {
            Button("English") { startListen(original: false) }
            Button("Original Language") { startListen(original: true) }
            Button("Cancel", role: .cancel) { pending = nil }
        } message: {
            Text("Choose the original language or English.")
        }
    }

    private func startListen(original: Bool) {
        guard let place = pending else { return }
        model.speak(book: place.bookId, chapter: place.chapter, verse: place.verse, original: original)
        path.append(.reader(place.bookId, place.chapter, place.verse))
        pending = nil
    }
}

struct VerseStartSheet: View {
    @EnvironmentObject var model: AppModel
    let place: ScripturePlace
    var onPick: (Int) -> Void

    var body: some View {
        let verses = model.library.chapter(translation: "kjv", book: place.bookId, chapter: place.chapter)
        NavigationStack {
            List(verses, id: \.0) { verse, _ in
                Button(ChapterWords.verse(verse)) { onPick(verse) }
            }
            .navigationTitle("Start at a verse")
        }
    }
}

struct ReaderView: View {
    @EnvironmentObject var model: AppModel
    let book: Int
    let chapter: Int
    let verse: Int
    @Binding var path: [Route]
    @State private var sheetVerse: Int?
    @State private var jump = false
    @State private var listenAsk = false

    var body: some View {
        let rows = model.library.chapter(translation: model.translation, book: book, chapter: chapter)
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 14) {
                    ForEach(rows, id: \.0) { number, text in
                        Button {
                            sheetVerse = number
                        } label: {
                            HStack(alignment: .top) {
                                Text("\(number)").bold().foregroundStyle(.brown)
                                Text(text).multilineTextAlignment(.leading)
                            }
                            .padding(6)
                            .background(highlightColor(model.highlight(book: book, chapter: chapter, verse: number)))
                        }
                        .buttonStyle(.plain)
                        .id(number)
                    }
                }
                .padding()
            }
            .onAppear {
                proxy.scrollTo(verse, anchor: .top)
                if ScreenshotLaunch.opensVerseSheet {
                    sheetVerse = verse
                }
            }
        }
        .navigationTitle("\(BibleBooks.book(book).name) \(chapter)")
        .toolbar {
            ToolbarItem(placement: .primaryAction) {
                VStack {
                    Button("Play") { listenAsk = true }
                    Button { jump = true } label: { Image(systemName: "magnifyingglass") }
                }
            }
        }
        .sheet(isPresented: Binding(get: { sheetVerse != nil }, set: { if !$0 { sheetVerse = nil } })) {
            if let sheetVerse {
                VerseSheetView(book: book, chapter: chapter, verse: sheetVerse, path: $path)
            }
        }
        .sheet(isPresented: $jump) { JumpView(path: $path) }
        .alert("Listen in", isPresented: $listenAsk) {
            Button("English") { model.speak(book: book, chapter: chapter, verse: sheetVerse ?? verse, original: false) }
            Button("Original Language") { model.speak(book: book, chapter: chapter, verse: sheetVerse ?? verse, original: true) }
        }
    }
}

struct VerseSheetView: View {
    @EnvironmentObject var model: AppModel
    let book: Int
    let chapter: Int
    let verse: Int
    @Binding var path: [Route]
    @State private var highlightOpen = false
    @State private var editing = false
    @State private var draft = ""
    @State private var listenAsk = false

    var body: some View {
        let note = model.library.note(book: book, chapter: chapter, verse: verse)
        ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Text(BibleBooks.book(book).cite(chapter, verse)).font(.title)
                    Spacer()
                    Button("Play") { listenAsk = true }
                }
                Text(model.library.verse(translation: model.translation, book: book, chapter: chapter, verse: verse))
                HStack {
                    Spacer()
                    Button("Highlight") { highlightOpen.toggle() }
                }
                if highlightOpen {
                    HStack {
                        ForEach(["gold", "green", "blue", "rose"], id: \.self) { color in
                            Button(color) { model.setHighlight(book: book, chapter: chapter, verse: verse, color: color); highlightOpen = false }
                        }
                        Button("None") { model.setHighlight(book: book, chapter: chapter, verse: verse, color: nil); highlightOpen = false }
                    }
                }
                Button {
                    draft = model.noteText(book: book, chapter: chapter, verse: verse)
                    editing = true
                } label: {
                    VStack(alignment: .leading) {
                        Text("Your Notes").font(.headline)
                        Text(model.noteText(book: book, chapter: chapter, verse: verse).isEmpty ? "Tap to add a note" : model.noteText(book: book, chapter: chapter, verse: verse))
                    }
                }
                Text("Shared Notes").font(.headline)
                let shared = model.shared.filter { $0.book == book && $0.chapter == chapter && $0.verse == verse }
                if shared.isEmpty { Text("No shared notes on this verse.") }
                ForEach(shared, id: \.self) { item in
                    Text(item.author).bold()
                    Text(item.body)
                }
                if let note {
                    Text("Study notes").font(.headline)
                    labeled("Parallels", note.parallels)
                    labeled("Historical sense", note.historical)
                    labeled("Variants", note.variants)
                }
                Text("Cross-references").font(.headline)
                ForEach(model.library.crossReferences(book: book, chapter: chapter, verse: verse), id: \.self) { place in
                    Button(BibleBooks.book(place.bookId).cite(place.chapter, place.verse)) { model.peek = place }
                }
                Button("Compare two texts") { path.append(.compare(book, chapter)) }
                Button("Greek and Hebrew") {
                    path.append(.word(BibleBooks.book(book).testament == "OT" ? "heb" : "grc", book, chapter, verse))
                }
            }
            .padding()
        }
        .sheet(isPresented: $editing) {
            NavigationStack {
                VStack(alignment: .leading) {
                    Text(BibleBooks.book(book).cite(chapter, verse)).font(.title2)
                    Text(model.library.verse(translation: model.translation, book: book, chapter: chapter, verse: verse))
                    TextEditor(text: $draft).frame(minHeight: 160)
                }
                .padding()
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancel") { editing = false } }
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Save") {
                            model.saveNote(book: book, chapter: chapter, verse: verse, body: draft)
                            editing = false
                        }
                    }
                }
            }
        }
        .alert("Listen in", isPresented: $listenAsk) {
            Button("English") { model.speak(book: book, chapter: chapter, verse: verse, original: false) }
            Button("Original Language") { model.speak(book: book, chapter: chapter, verse: verse, original: true) }
        }
    }

    private func labeled(_ title: String, _ body: String) -> some View {
        Group {
            if !body.isEmpty {
                Text(title).foregroundStyle(.brown)
                Text(body)
            }
        }
    }
}

struct VersePeekView: View {
    @EnvironmentObject var model: AppModel
    let place: ScripturePlace
    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(BibleBooks.book(place.bookId).cite(place.chapter, place.verse)).font(.title)
            Text(model.library.verse(translation: model.translation, book: place.bookId, chapter: place.chapter, verse: place.verse))
            if let note = model.library.note(book: place.bookId, chapter: place.chapter, verse: place.verse) {
                Text(note.historical)
            }
            Button("Play") { model.speak(book: place.bookId, chapter: place.chapter, verse: place.verse, original: false) }
            Button("Go to chapter") { model.peek = nil }
        }
        .padding()
    }
}

struct JumpView: View {
    @Binding var path: [Route]
    @State private var query = ""
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        NavigationStack {
            Form {
                TextField("John 3:16 or Rom 8", text: $query)
                Button("Go") {
                    if let place = ReferenceJump.parse(query) {
                        dismiss()
                        path.append(.reader(place.bookId, place.chapter, place.verse))
                    }
                }
                ForEach(BibleBooks.all) { book in
                    Button(book.name) {
                        dismiss()
                        path.append(.reader(book.id, 1, 1))
                    }
                }
            }
            .navigationTitle("Go to")
        }
    }
}

struct CompareView: View {
    @EnvironmentObject var model: AppModel
    let book: Int
    let chapter: Int
    @State private var left = "mft"
    @State private var right = "kjv"
    let choices = [("mft", "Miller"), ("bsb", "BSB"), ("web", "WEB"), ("kjv", "KJV"), ("grc", "Greek"), ("heb", "Hebrew"), ("lxx", "LXX")]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading) {
                Text("Left")
                picker($left)
                Text("Right")
                picker($right)
                let a = Dictionary(uniqueKeysWithValues: model.library.chapter(translation: left, book: book, chapter: chapter))
                let b = Dictionary(uniqueKeysWithValues: model.library.chapter(translation: right, book: book, chapter: chapter))
                ForEach(Array(Set(a.keys).union(b.keys)).sorted(), id: \.self) { verse in
                    HStack(alignment: .top) {
                        Text(a[verse] ?? "").frame(maxWidth: .infinity, alignment: .leading)
                        Text(b[verse] ?? "").frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
            }
            .padding()
        }
        .navigationTitle("\(BibleBooks.book(book).name) \(chapter)")
    }

    private func picker(_ value: Binding<String>) -> some View {
        HStack {
            ForEach(choices, id: \.0) { id, label in
                Button(label) { value.wrappedValue = id }
                    .buttonStyle(.bordered)
            }
        }
    }
}

struct MoreView: View {
    @Binding var path: [Route]
    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                more("Reference") { path.append(.reference) }
                more("Verse of the day") { path.append(.reader(43, 3, 16)) }
                more("Search") { path.append(.search) }
                more("Reading plans") { path.append(.plans) }
                more("Highlights and bookmarks") { path.append(.marks) }
                more("Shared Notes") { path.append(.studies) }
                more("Sermons") { path.append(.sermons) }
                more("Listen help") { path.append(.help) }
                more("Settings") { path.append(.settings) }
            }
            .padding()
        }
        .navigationTitle("More")
    }

    private func more(_ title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) { Text(title).font(.title2).frame(maxWidth: .infinity) }
            .buttonStyle(.borderedProminent)
    }
}

struct ReferenceIndexView: View {
    @Binding var path: [Route]
    let books = [
        ("words", "Words of Christ"),
        ("beings", "Spiritual Beings in the Bible"),
        ("realms", "Spiritual Realms in the Bible"),
        ("festivals", "Festivals and Celebrations of the Bible"),
        ("timeline", "Gospel Timeline: The Four Witness Statements"),
    ]
    var body: some View {
        List(books, id: \.0) { id, title in
            Button(title) { path.append(.referenceBook(id)) }
        }
        .navigationTitle("Reference")
    }
}

struct ReferenceBookView: View {
    @EnvironmentObject var model: AppModel
    let id: String
    @State private var section = ""
    @State private var open = false
    @State private var sections: [String] = []
    @State private var lines: [ReferenceLine] = []

    var body: some View {
        VStack(alignment: .leading) {
            Button(open ? "\(section) ▴" : "\(section) ▾") { open.toggle() }
                .padding(.horizontal)
            if open {
                ScrollView {
                    ForEach(sections, id: \.self) { title in
                        Button(title) { section = title; open = false; load() }
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(.horizontal)
                    }
                }
            }
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 10) {
                    ForEach(Array(lines.enumerated()), id: \.offset) { _, line in
                        if !line.title.isEmpty { Text(line.title).font(.headline) }
                        if !line.body.isEmpty { Text(line.body) }
                        if !line.reference.isEmpty {
                            Button(line.reference) {
                                if let place = ReferenceJump.parse(line.reference) { model.peek = place }
                            }
                        }
                    }
                }
                .padding()
            }
        }
        .navigationTitle(title())
        .onAppear(perform: loadIndex)
    }

    private func title() -> String {
        switch id {
        case "words": return "Words of Christ"
        case "beings": return "Spiritual Beings in the Bible"
        case "realms": return "Spiritual Realms in the Bible"
        case "festivals": return "Festivals and Celebrations of the Bible"
        default: return "Gospel Timeline"
        }
    }

    private func fileName() -> String {
        switch id {
        case "words": return "words-of-christ"
        case "beings": return "spiritual-beings"
        case "realms": return "spiritual-realms"
        case "festivals": return "festivals"
        default: return "gospel-timeline"
        }
    }

    private func loadIndex() {
        guard let url = Bundle.main.url(forResource: fileName(), withExtension: "json", subdirectory: "references"),
              let data = try? Data(contentsOf: url),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return }
        sections = ReferenceContent.sections(id: id, json: json)
        section = sections.first ?? "Introduction"
        load()
    }

    private func load() {
        guard let url = Bundle.main.url(forResource: fileName(), withExtension: "json", subdirectory: "references"),
              let data = try? Data(contentsOf: url),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return }
        var links: [Int: [String]] = [:]
        if id == "timeline",
           let linkURL = Bundle.main.url(forResource: "words-of-christ-timeline-links", withExtension: "json", subdirectory: "references"),
           let linkData = try? Data(contentsOf: linkURL),
           let linkJSON = try? JSONSerialization.jsonObject(with: linkData) as? [String: Any] {
            for link in linkJSON["links"] as? [[String: Any]] ?? [] {
                let title = link["title"] as? String ?? ""
                for event in link["events"] as? [[String: Any]] ?? [] {
                    let order = event["order"] as? Int ?? 0
                    links[order, default: []].append(title)
                }
            }
        }
        lines = ReferenceContent.lines(id: id, json: json, section: section, links: links)
    }
}

struct StudiesView: View {
    @EnvironmentObject var model: AppModel
    @State private var name = ""
    @State private var passage = ""
    var body: some View {
        List {
            Text("A shared set of notes. Each person keeps their own copy. Sharing a file never replaces your notes.")
            TextField("Study name", text: $name)
            TextField("Passage (optional)", text: $passage)
            Button("Create study") {
                model.studies.append(SharedStudy(id: UUID().uuidString, name: name, passage: passage))
                model.save()
                name = ""; passage = ""
            }
            ForEach(model.studies) { study in
                VStack(alignment: .leading) {
                    Text(study.name)
                    Button("Save as reading plan") {
                        model.plans.append(SavedPlan(id: study.id, name: study.name, creator: "Me", days: [study.passage]))
                    }
                    Button("Delete study", role: .destructive) {
                        model.studies.removeAll { $0.id == study.id }
                        model.save()
                    }
                }
            }
            ForEach(Array(Set(model.shared.map(\.author))), id: \.self) { author in
                Button("Delete group \(author)", role: .destructive) {
                    model.shared.removeAll { $0.author == author }
                    model.save()
                }
            }
        }
        .navigationTitle("Shared Notes")
    }
}

struct SermonsView: View {
    @EnvironmentObject var model: AppModel
    @Binding var path: [Route]
    @State private var title = ""
    var body: some View {
        List {
            TextField("Sermon title", text: $title)
            Button("Create sermon") {
                let sermon = Sermon(id: UUID().uuidString, title: title, outline: "", passages: [])
                model.sermons.append(sermon)
                model.save()
                title = ""
                path.append(.sermon(sermon.id))
            }
            ForEach(model.sermons) { sermon in
                Button(sermon.title) { path.append(.sermon(sermon.id)) }
            }
        }
        .navigationTitle("Sermons")
    }
}

struct SermonDetailView: View {
    @EnvironmentObject var model: AppModel
    let id: String
    @State private var passage = ""
    @State private var left = "mft"
    @State private var right = "kjv"
    @State private var hosted = ""
    @State private var confirmDelete = false
    @State private var contextPassage = ""

    var body: some View {
        let index = model.sermons.firstIndex { $0.id == id }
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                if let index {
                    TextField("Outline and point headings", text: Binding(
                        get: { model.sermons[index].outline },
                        set: { model.sermons[index].outline = $0; model.save() }
                    ))
                    TextField("Add a passage, such as Luke 1:37-38", text: $passage)
                    Button("Add passage") {
                        model.sermons[index].passages.append(passage)
                        model.save()
                        passage = ""
                    }
                    Text("Left")
                    comparePicker($left)
                    Text("Right")
                    comparePicker($right)
                    ForEach(model.sermons[index].passages, id: \.self) { item in
                        sermonCard(item)
                    }
                    TextField("Hosted file URL for the QR code", text: $hosted)
                    Button("Share sermon notes") { shareNotes() }
                    Button("Delete sermon", role: .destructive) { confirmDelete = true }
                }
            }
            .padding()
        }
        .navigationTitle(model.sermons.first { $0.id == id }?.title ?? "Sermon")
        .alert("Delete this sermon?", isPresented: $confirmDelete) {
            Button("Delete", role: .destructive) {
                model.sermons.removeAll { $0.id == id }
                model.save()
            }
            Button("Cancel", role: .cancel) {}
        }
        .alert("Cross-references, parallels & context", isPresented: Binding(
            get: { !contextPassage.isEmpty },
            set: { if !$0 { contextPassage = "" } }
        )) {
            Button("Close", role: .cancel) { contextPassage = "" }
        } message: {
            Text(contextText())
        }
    }

    private func sermonCard(_ item: String) -> some View {
        VStack(alignment: .leading) {
            Text(item).font(.headline)
            if let place = ReferenceJump.parse(item) {
                Text(model.library.verse(translation: left, book: place.bookId, chapter: place.chapter, verse: place.verse))
                Text(model.library.verse(translation: right, book: place.bookId, chapter: place.chapter, verse: place.verse))
                Button("Cross-references, parallels & context") { contextPassage = item }
            }
        }
        .padding(8)
    }

    private func contextText() -> String {
        guard let place = ReferenceJump.parse(contextPassage) else { return "" }
        let note = model.library.note(book: place.bookId, chapter: place.chapter, verse: place.verse)
        let refs = model.library.crossReferences(book: place.bookId, chapter: place.chapter, verse: place.verse)
            .map { BibleBooks.book($0.bookId).cite($0.chapter, $0.verse) }
            .joined(separator: "\n")
        return [note?.parallels, note?.historical, refs].compactMap { $0 }.filter { !$0.isEmpty }.joined(separator: "\n\n")
    }

    private func shareNotes() {
        guard let sermon = model.sermons.first(where: { $0.id == id }) else { return }
        let notes = sermon.passages.compactMap { ReferenceJump.parse($0) }.compactMap { place -> (Int, Int, Int, String)? in
            let body = model.noteText(book: place.bookId, chapter: place.chapter, verse: place.verse)
            guard !body.isEmpty else { return nil }
            return (place.bookId, place.chapter, place.verse, body)
        }
        let json = ShareFiles.notesJSON(author: sermon.title, notes: notes)
        UIPasteboardBridge.copy(json)
        model.prepareShare(text: json, hostedURL: hosted)
    }

    private func comparePicker(_ value: Binding<String>) -> some View {
        HStack {
            ForEach([("mft", "Miller"), ("bsb", "BSB"), ("web", "WEB"), ("kjv", "KJV"), ("grc", "Greek"), ("heb", "Hebrew"), ("lxx", "LXX")], id: \.0) { id, label in
                Button(label) { value.wrappedValue = id }.buttonStyle(.bordered)
            }
        }
    }
}

struct PlansView: View {
    @EnvironmentObject var model: AppModel
    @Binding var path: [Route]
    @State private var importing = false
    @State private var hosted = ""
    var body: some View {
        List {
            Button("Guided studies") { path.append(.guided) }
            ForEach(model.plans) { plan in
                VStack(alignment: .leading) {
                    Text(plan.name)
                    Text(plan.days.joined(separator: ", "))
                    Button("Share plan") {
                        let json = ShareFiles.planJSON(name: plan.name, creator: plan.creator, days: plan.days)
                        UIPasteboardBridge.copy(json)
                        model.prepareShare(text: json, hostedURL: hosted)
                    }
                    Button("Delete", role: .destructive) {
                        model.plans.removeAll { $0.id == plan.id }
                        model.save()
                    }
                }
            }
            DatePicker("Daily reminder", selection: reminderBinding, displayedComponents: .hourAndMinute)
            Toggle("Reminder on", isOn: $model.reminderOn)
            Button("Save reminder") { model.scheduleReminder() }
            TextField("Hosted file URL for the QR code", text: $hosted)
            Button("Import plan or notes file") { importing = true }
            if !model.shareMessage.isEmpty { Text(model.shareMessage) }
        }
        .navigationTitle("Reading plans")
        .fileImporter(isPresented: $importing, allowedContentTypes: [.json, .plainText, .data]) { result in
            if case .success(let url) = result {
                let accessed = url.startAccessingSecurityScopedResource()
                defer { if accessed { url.stopAccessingSecurityScopedResource() } }
                if let text = try? String(contentsOf: url) {
                    model.importText(text)
                }
            }
        }
    }

    private var reminderBinding: Binding<Date> {
        Binding(
            get: {
                Calendar.current.date(from: DateComponents(hour: model.reminderHour, minute: model.reminderMinute)) ?? Date()
            },
            set: {
                model.reminderHour = Calendar.current.component(.hour, from: $0)
                model.reminderMinute = Calendar.current.component(.minute, from: $0)
            }
        )
    }
}

struct GuidedListView: View {
    @Binding var path: [Route]
    var body: some View {
        List {
            Button("The God Who Comes Looking") { path.append(.guidedPlan("guided-braid")) }
            Button("The Gift We Keep Trying to Own") { path.append(.guidedPlan("guided-gift")) }
            Button("God and the Nations") { path.append(.guidedPlan("guided-nations")) }
        }
        .navigationTitle("Guided studies")
    }
}

struct GuidedPlanView: View {
    let id: String
    @Binding var path: [Route]
    var body: some View {
        let sessions = loadSessions()
        List(sessions, id: \.0) { number, title, reference in
            Button("Session \(number) · \(title)") {
                if let place = ReferenceJump.parse(reference) {
                    path.append(.reader(place.bookId, place.chapter, place.verse))
                }
            }
        }
        .navigationTitle(id)
    }

    private func loadSessions() -> [(Int, String, String)] {
        guard let url = Bundle.main.url(forResource: id, withExtension: "json", subdirectory: "studies"),
              let data = try? Data(contentsOf: url),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let sessions = json["sessions"] as? [[String: Any]] else { return [] }
        return sessions.map { session in
            let passages = session["passages"] as? [[String: Any]] ?? []
            return (session["session"] as? Int ?? 0, session["title"] as? String ?? "", passages.first?["reference"] as? String ?? "")
        }
    }
}

struct SettingsView: View {
    @EnvironmentObject var model: AppModel
    var body: some View {
        Form {
            Picker("Translation", selection: $model.translation) {
                Text("Miller").tag("mft")
                Text("BSB").tag("bsb")
                Text("WEB").tag("web")
                Text("KJV").tag("kjv")
            }
            Picker("Speed", selection: $model.speechRate) {
                ForEach([Float(0.5), 0.6, 0.7, 0.8, 1, 1.2, 1.5], id: \.self) { rate in
                    Text(String(format: "%.1f×", rate)).tag(rate)
                }
            }
            Picker("Voice", selection: $model.voicePreference) {
                Text("Male").tag("male")
                Text("Female").tag("female")
                ForEach(AVSpeechSynthesisVoice.speechVoices(), id: \.identifier) { voice in
                    Text(voice.name).tag(voice.identifier)
                }
            }
            Text("Male is preferred for Hebrew, Aramaic, and Greek when an offline male voice is installed. Download more voices in Settings.")
            Button("Open speech settings") { openSpeechSettings() }
            Text(LaunchCopy.full)
        }
        .navigationTitle("Settings")
    }
}

struct ListenHelpView: View {
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                Text("If Listen does not start, check these.")
                Text("1. Open speech settings and download a voice. English is required. Hebrew and Greek are optional.")
                Text("2. Aramaic is read with the Hebrew voice. Original-language pronunciation is a modern approximation.")
                Text("3. Turn the media volume up.")
                Text("4. Choose Male, Female, or a specific voice in Settings.")
                Button("Open speech settings") { openSpeechSettings() }
            }
            .padding()
        }
        .navigationTitle("Listen help")
    }
}

struct MarksView: View {
    @EnvironmentObject var model: AppModel
    @Binding var path: [Route]
    var body: some View {
        List(model.highlights, id: \.self) { mark in
            HStack {
                Button("\(BibleBooks.book(mark.book).cite(mark.chapter, mark.verse)) \(mark.color)") {
                    path.append(.reader(mark.book, mark.chapter, mark.verse))
                }
                Button("Delete", role: .destructive) {
                    model.setHighlight(book: mark.book, chapter: mark.chapter, verse: mark.verse, color: nil)
                }
            }
        }
        .navigationTitle("Highlights and bookmarks")
    }
}

struct SearchView: View {
    @EnvironmentObject var model: AppModel
    @Binding var path: [Route]
    @State private var query = ""
    var body: some View {
        let jump = ReferenceJump.parse(query)
        let miller = model.library.searchMiller(query)
        let hits = model.library.search(query)
        List {
            TextField("Search the Bible, or type Luke 1:37", text: $query)
            if let jump {
                Button("Go to \(query.trimmingCharacters(in: .whitespacesAndNewlines))") {
                    path.append(.reader(jump.bookId, jump.chapter, jump.verse))
                }
            }
            ForEach(Array(miller.enumerated()), id: \.offset) { _, hit in
                Button {
                    model.peek = ScripturePlace(bookId: hit.0, chapter: hit.1, verse: hit.2)
                } label: {
                    VStack(alignment: .leading) {
                        Text("\(BibleBooks.book(hit.0).cite(hit.1, hit.2)) · MFT")
                        Text(String(hit.3.prefix(280)))
                    }
                }
            }
            ForEach(Array(hits.enumerated()), id: \.offset) { _, hit in
                Button {
                    model.peek = ScripturePlace(bookId: hit.1, chapter: hit.2, verse: hit.3)
                } label: {
                    VStack(alignment: .leading) {
                        Text("\(BibleBooks.book(hit.1).cite(hit.2, hit.3)) · \(hit.0)")
                        Text(String(hit.4.prefix(280)))
                    }
                }
            }
            if !query.isEmpty && jump == nil && miller.isEmpty && hits.isEmpty {
                Text("No verses matched.")
            }
        }
        .navigationTitle("Search")
    }
}

struct WordListView: View {
    @EnvironmentObject var model: AppModel
    let lang: String
    let book: Int
    let chapter: Int
    let verse: Int
    var body: some View {
        List(Array(model.library.words(lang: lang, book: book, chapter: chapter, verse: verse).enumerated()), id: \.offset) { _, word in
            VStack(alignment: .leading) {
                Text(word.lemma).font(.title2)
                Text(word.gloss)
                Text(word.definition)
            }
        }
        .navigationTitle("Word")
    }
}

func highlightColor(_ name: String?) -> Color {
    switch name {
    case "gold": return Color.yellow.opacity(0.35)
    case "green": return Color.green.opacity(0.25)
    case "blue": return Color.blue.opacity(0.2)
    case "rose": return Color.pink.opacity(0.25)
    default: return Color.clear
    }
}

extension BibleBook {
    func cite(_ chapter: Int, _ verse: Int) -> String {
        chapters == 1 ? "\(name) \(verse)" : "\(name) \(chapter):\(verse)"
    }
}

enum UIPasteboardBridge {
    static func copy(_ text: String) {
        #if canImport(UIKit)
        UIPasteboard.general.string = text
        #endif
    }
}

#if canImport(UIKit)
import UIKit
#endif
