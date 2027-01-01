import Foundation
import SwiftUI
import MillerBibleCore
import AVFoundation
import UserNotifications

struct UserNote: Codable, Hashable {
    var book: Int
    var chapter: Int
    var verse: Int
    var body: String
}

struct Highlight: Codable, Hashable {
    var book: Int
    var chapter: Int
    var verse: Int
    var color: String
}

struct Sermon: Codable, Identifiable, Hashable {
    var id: String
    var title: String
    var outline: String
    var passages: [String]
}

struct SharedStudy: Codable, Identifiable, Hashable {
    var id: String
    var name: String
    var passage: String
}

struct SavedPlan: Codable, Identifiable, Hashable {
    var id: String
    var name: String
    var creator: String
    var days: [String]
}

struct SharedNote: Codable, Hashable {
    var author: String
    var book: Int
    var chapter: Int
    var verse: Int
    var body: String
}

@MainActor
final class AppModel: ObservableObject {
    @Published var ready = false
    @Published var error = ""
    @Published var translation = "mft"
    @Published var notes: [UserNote] = []
    @Published var highlights: [Highlight] = []
    @Published var sermons: [Sermon] = []
    @Published var studies: [SharedStudy] = []
    @Published var plans: [SavedPlan] = []
    @Published var shared: [SharedNote] = []
    @Published var speechRate: Float = 1
    @Published var voicePreference = "male"
    @Published var reminderHour = 7
    @Published var reminderMinute = 0
    @Published var reminderOn = false
    @Published var listening = false
    @Published var listenStatus = ""
    @Published var peek: ScripturePlace?
    @Published var listenFailure = ""
    @Published var listenFailureOriginal = false
    @Published var pendingListen: ScripturePlace?
    @Published var shareMessage = ""
    @Published var qrText = ""

    let library = BibleLibrary()
    private let speech = SpeechBox()
    private var queue: [String] = []
    private var speechLanguage = "en-US"

    func start() async {
        do {
            let resources = Bundle.main.resourceURL ?? URL(fileURLWithPath: "Resources")
            let work = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
                .appendingPathComponent("MillerFamilyBible")
            try library.open(resources: resources, work: work)
            load()
            ready = true
        } catch {
            self.error = "The Bible text could not be opened."
        }
    }

    func noteText(book: Int, chapter: Int, verse: Int) -> String {
        notes.first { $0.book == book && $0.chapter == chapter && $0.verse == verse }?.body ?? ""
    }

    func saveNote(book: Int, chapter: Int, verse: Int, body: String) {
        notes.removeAll { $0.book == book && $0.chapter == chapter && $0.verse == verse }
        if !body.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            notes.append(UserNote(book: book, chapter: chapter, verse: verse, body: body))
        }
        persist()
    }

    func highlight(book: Int, chapter: Int, verse: Int) -> String? {
        highlights.first { $0.book == book && $0.chapter == chapter && $0.verse == verse }?.color
    }

    func setHighlight(book: Int, chapter: Int, verse: Int, color: String?) {
        highlights.removeAll { $0.book == book && $0.chapter == chapter && $0.verse == verse }
        if let color { highlights.append(Highlight(book: book, chapter: chapter, verse: verse, color: color)) }
        persist()
    }

    func speak(book: Int, chapter: Int, verse: Int, original: Bool) {
        stop()
        let language = original ? (BibleBooks.book(book).testament == "OT" ? "he-IL" : "el-GR") : "en-US"
        let voices = AVSpeechSynthesisVoice.speechVoices().filter { $0.language.hasPrefix(String(language.prefix(2))) }
        if voices.isEmpty && AVSpeechSynthesisVoice(language: language) == nil {
            let name = original ? (BibleBooks.book(book).testament == "OT" ? "Hebrew" : "Greek") : "English"
            listenFailure = "This device has no \(name) voice. Aramaic is read with the Hebrew voice. Open Settings to download a voice, or listen in English."
            listenFailureOriginal = original
            pendingListen = ScripturePlace(bookId: book, chapter: chapter, verse: verse)
            return
        }
        var lines: [String] = []
        var bookId = book
        var chapterId = chapter
        var start = verse
        while bookId <= 66 {
            let info = BibleBooks.book(bookId)
            let rows = original
                ? library.chapter(translation: info.testament == "OT" ? "heb" : "grc", book: bookId, chapter: chapterId)
                : library.chapter(translation: translation, book: bookId, chapter: chapterId)
            for row in rows where row.0 >= start {
                lines.append(row.1)
            }
            start = 1
            if chapterId < info.chapters { chapterId += 1 }
            else { bookId += 1; chapterId = 1 }
        }
        queue = lines
        speechLanguage = language
        listening = true
        listenStatus = original ? "Reading the original language. Aramaic uses the Hebrew voice." : "Reading"
        speech.onFinish = { [weak self] in self?.speakNext() }
        speakNext()
    }

    func stop() {
        speech.stop()
        queue = []
        listening = false
        listenStatus = ""
    }

    func save() { persist() }

    private func speakNext() {
        guard !queue.isEmpty else { listening = false; return }
        let utterance = AVSpeechUtterance(string: queue.removeFirst())
        utterance.rate = min(AVSpeechUtteranceMaximumSpeechRate, max(AVSpeechUtteranceMinimumSpeechRate, AVSpeechUtteranceDefaultSpeechRate * speechRate))
        utterance.voice = preferredVoice(language: speechLanguage)
        speech.speak(utterance)
    }

    private func preferredVoice(language: String) -> AVSpeechSynthesisVoice? {
        let voices = AVSpeechSynthesisVoice.speechVoices().filter { $0.language.hasPrefix(String(language.prefix(2))) }
        if voicePreference != "male" && voicePreference != "female" {
            return voices.first { $0.identifier == voicePreference } ?? voices.first ?? AVSpeechSynthesisVoice(language: language)
        }
        let female = voicePreference == "female"
        return voices.first { voiceMatches($0, female: female) } ?? voices.first ?? AVSpeechSynthesisVoice(language: language)
    }

    private func voiceMatches(_ voice: AVSpeechSynthesisVoice, female: Bool) -> Bool {
        if #available(iOS 17.0, macOS 14.0, *) {
            return female ? voice.gender == .female : voice.gender == .male
        }
        let name = voice.name.lowercased()
        if female { return name.contains("female") }
        return name.contains("male") && !name.contains("female")
    }

    func importText(_ text: String) {
        if let plan = ShareFiles.parsePlan(text) {
            plans.append(SavedPlan(id: UUID().uuidString, name: plan.0, creator: plan.1, days: plan.2))
            shareMessage = "Saved the plan \(plan.0)."
            persist()
            return
        }
        if let notes = ShareFiles.parseNotes(text) {
            for note in notes.1 {
                shared.append(SharedNote(author: notes.0, book: note.0, chapter: note.1, verse: note.2, body: note.3))
            }
            shareMessage = "Saved \(notes.1.count) shared notes from \(notes.0)."
            persist()
            return
        }
        shareMessage = "That file is not a Miller Family Bible notes or plan file."
    }

    func prepareShare(text: String, hostedURL: String) {
        if !hostedURL.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            qrText = hostedURL.trimmingCharacters(in: .whitespacesAndNewlines)
            shareMessage = "QR code ready for the hosted file."
        } else if ShareFiles.qrFits(text) {
            qrText = text
            shareMessage = "QR code holds this small note set."
        } else {
            qrText = ""
            shareMessage = "This set is too large for a QR code. Share the file, or paste the hosted file URL to make a QR code."
        }
    }

    func scheduleReminder() {
        let center = UNUserNotificationCenter.current()
        center.removeAllPendingNotificationRequests()
        guard reminderOn else { return }
        center.requestAuthorization(options: [.alert, .sound]) { _, _ in }
        var parts = DateComponents()
        parts.hour = reminderHour
        parts.minute = reminderMinute
        let content = UNMutableNotificationContent()
        content.title = "Miller Family Bible"
        content.body = "Today’s reading is ready."
        let trigger = UNCalendarNotificationTrigger(dateMatching: parts, repeats: true)
        center.add(UNNotificationRequest(identifier: "plan", content: content, trigger: trigger))
        persist()
    }

    private var store: URL {
        FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("MillerFamilyBible/user.json")
    }

    private func persist() {
        let payload: [String: Any] = [
            "translation": translation,
            "speechRate": speechRate,
            "voicePreference": voicePreference,
            "reminderHour": reminderHour,
            "reminderMinute": reminderMinute,
            "reminderOn": reminderOn,
        ]
        let encoder = JSONEncoder()
        let blob = UserBlob(notes: notes, highlights: highlights, sermons: sermons, studies: studies, plans: plans, shared: shared, settings: payload.compactMapValues { "\($0)" })
        if let data = try? encoder.encode(blob) {
            try? FileManager.default.createDirectory(at: store.deletingLastPathComponent(), withIntermediateDirectories: true)
            try? data.write(to: store)
        }
    }

    private func load() {
        guard let data = try? Data(contentsOf: store), let blob = try? JSONDecoder().decode(UserBlob.self, from: data) else { return }
        notes = blob.notes
        highlights = blob.highlights
        sermons = blob.sermons
        studies = blob.studies
        plans = blob.plans
        shared = blob.shared
        translation = blob.settings["translation"] ?? "mft"
        speechRate = Float(blob.settings["speechRate"] ?? "1") ?? 1
        voicePreference = blob.settings["voicePreference"] ?? "male"
        reminderHour = Int(blob.settings["reminderHour"] ?? "7") ?? 7
        reminderMinute = Int(blob.settings["reminderMinute"] ?? "0") ?? 0
        reminderOn = (blob.settings["reminderOn"] ?? "false") == "true"
    }
}

private final class SpeechBox: NSObject, AVSpeechSynthesizerDelegate {
    private let synthesizer = AVSpeechSynthesizer()
    var onFinish: (() -> Void)?

    override init() {
        super.init()
        synthesizer.delegate = self
    }

    func speak(_ utterance: AVSpeechUtterance) { synthesizer.speak(utterance) }
    func stop() { synthesizer.stopSpeaking(at: .immediate) }

    func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didFinish utterance: AVSpeechUtterance) {
        DispatchQueue.main.async { self.onFinish?() }
    }
}

private struct UserBlob: Codable {
    var notes: [UserNote]
    var highlights: [Highlight]
    var sermons: [Sermon]
    var studies: [SharedStudy]
    var plans: [SavedPlan]
    var shared: [SharedNote]
    var settings: [String: String]
}
