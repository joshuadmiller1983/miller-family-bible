import XCTest
@testable import MillerBibleCore

final class CoreTests: XCTestCase {
    func testChapterWordsAndJump() {
        XCTAssertEqual(ChapterWords.chapter(1), "Chapter One")
        XCTAssertEqual(ChapterWords.verse(176), "Verse One Hundred Seventy Six")
        XCTAssertEqual(ReferenceJump.parse("John 3:16"), ScripturePlace(bookId: 43, chapter: 3, verse: 16))
        XCTAssertEqual(ReferenceJump.parse("Rom 8"), ScripturePlace(bookId: 45, chapter: 8, verse: 1))
    }

    func testVerseOfTheDayMatchesTheAndroidList() {
        XCTAssertEqual(VerseOfTheDay.verses.count, 95)
        XCTAssertEqual(VerseOfTheDay.reference(dayOfYear: 1).0, 43)
        XCTAssertEqual(LaunchCopy.short, "Read. Study. Discover.")
        XCTAssertTrue(LaunchCopy.full.contains("Launch supported by Sarah's Smile of Illinois."))
    }

    func testBundledLibraryOpensAndKeepsYHWH() throws {
        let root = URL(fileURLWithPath: #filePath)
            .deletingLastPathComponent()
            .deletingLastPathComponent()
            .deletingLastPathComponent()
            .appendingPathComponent("Resources")
        let work = FileManager.default.temporaryDirectory.appendingPathComponent("miller-apple-test")
        try? FileManager.default.removeItem(at: work)
        let library = BibleLibrary()
        try library.open(resources: root, work: work)
        XCTAssertEqual(library.noteCount, 31102)
        let genesis = library.verse(translation: "mft", book: 1, chapter: 1, verse: 1)
        XCTAssertFalse(genesis.isEmpty)
        let john = library.verse(translation: "mft", book: 43, chapter: 3, verse: 16)
        XCTAssertFalse(john.contains("LORD"))
        XCTAssertFalse(library.crossReferences(book: 43, chapter: 3, verse: 16).isEmpty)
        XCTAssertFalse(library.words(lang: "grc", book: 43, chapter: 1, verse: 1).isEmpty)
        XCTAssertFalse(library.search("beginning").isEmpty)
        XCTAssertFalse(library.searchMiller("YHWH").isEmpty)
    }

    func testReferenceSectionsAndShareFiles() throws {
        let root = URL(fileURLWithPath: #filePath)
            .deletingLastPathComponent()
            .deletingLastPathComponent()
            .deletingLastPathComponent()
            .appendingPathComponent("Resources/references/words-of-christ.json")
        let json = try JSONSerialization.jsonObject(with: Data(contentsOf: root)) as? [String: Any] ?? [:]
        let sections = ReferenceContent.sections(id: "words", json: json)
        XCTAssertEqual(sections.first, "Matthew")
        XCTAssertFalse(ReferenceContent.lines(id: "words", json: json, section: "Matthew").isEmpty)
        let notes = ShareFiles.notesJSON(author: "Rev. Miller", notes: [(42, 1, 37, "A note")])
        XCTAssertTrue(ShareFiles.qrFits(notes))
        XCTAssertEqual(ShareFiles.parseNotes(notes)?.0, "Rev. Miller")
        let plan = ShareFiles.planJSON(name: "Advent", creator: "Ruth", days: ["Luke 1"])
        XCTAssertEqual(ShareFiles.parsePlan(plan)?.0, "Advent")
    }
}
