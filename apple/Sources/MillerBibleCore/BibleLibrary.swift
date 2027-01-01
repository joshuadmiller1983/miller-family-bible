import Foundation
import SQLite3
import zlib

public struct StudyNote: Sendable {
    public var english: String
    public var original: String
    public var variants: String
    public var parallels: String
    public var historical: String
}

public struct WordHit: Sendable {
    public var lemma: String
    public var strong: Int
    public var gloss: String
    public var definition: String
}

public final class BibleLibrary: @unchecked Sendable {
    private var scripture: OpaquePointer?
    private var study: OpaquePointer?
    private var notes: [Int: StudyNote] = [:]

    public init() {}

    public func open(resources: URL, work: URL) throws {
        try FileManager.default.createDirectory(at: work, withIntermediateDirectories: true)
        let scriptureURL = resources.appendingPathComponent("scripture.db")
        guard sqlite3_open_v2(scriptureURL.path, &scripture, SQLITE_OPEN_READONLY, nil) == SQLITE_OK else {
            throw LibraryError.open("scripture.db")
        }
        let studyURL = work.appendingPathComponent("study.db")
        if !FileManager.default.fileExists(atPath: studyURL.path) {
            let packed = try Data(contentsOf: resources.appendingPathComponent("study.bin.gz"))
            let raw = try gunzip(packed)
            try StudyBundle.install(raw, to: studyURL)
        }
        guard sqlite3_open_v2(studyURL.path, &study, SQLITE_OPEN_READONLY, nil) == SQLITE_OK else {
            throw LibraryError.open("study.db")
        }
        let notesData = try gunzip(Data(contentsOf: resources.appendingPathComponent("builtin-notes.json.gz")))
        notes = try Self.decodeNotes(notesData)
    }

    public var noteCount: Int { notes.count }

    public func note(book bookId: Int, chapter chapterId: Int, verse verseId: Int) -> StudyNote? {
        notes[Self.key(bookId, chapterId, verseId)]
    }

    public func chapter(translation: String, book bookId: Int, chapter chapterId: Int) -> [(Int, String)] {
        if translation == "mft" {
            return chapter(translation: "bsb", book: bookId, chapter: chapterId).map { verse, fallback in
                let english = note(book: bookId, chapter: chapterId, verse: verse)?.english ?? ""
                return (verse, english.isEmpty ? fallback : english)
            }
        }
        if ["grc", "heb", "lxx"].contains(translation) {
            return query(scripture, "SELECT verse, text FROM originals WHERE lang=? AND book=? AND chapter=? ORDER BY verse", [translation, bookId, chapterId])
        }
        return query(scripture, "SELECT verse, text FROM verses WHERE translation=? AND book=? AND chapter=? ORDER BY verse", [translation, bookId, chapterId])
    }

    public func verse(translation: String, book bookId: Int, chapter chapterId: Int, verse verseId: Int) -> String {
        chapter(translation: translation, book: bookId, chapter: chapterId).first { $0.0 == verseId }?.1 ?? ""
    }

    public func crossReferences(book: Int, chapter: Int, verse: Int, limit: Int = 16) -> [ScripturePlace] {
        let src = book * 65536 + chapter * 256 + verse
        var out: [ScripturePlace] = []
        var stmt: OpaquePointer?
        sqlite3_prepare_v2(study, "SELECT dst FROM xref WHERE src=? ORDER BY votes DESC LIMIT ?", -1, &stmt, nil)
        sqlite3_bind_int(stmt, 1, Int32(src))
        sqlite3_bind_int(stmt, 2, Int32(limit))
        while sqlite3_step(stmt) == SQLITE_ROW {
            let dst = Int(sqlite3_column_int(stmt, 0))
            out.append(ScripturePlace(bookId: dst / 65536, chapter: (dst / 256) % 256, verse: dst % 256))
        }
        sqlite3_finalize(stmt)
        return out
    }

    public func search(_ raw: String) -> [(String, Int, Int, Int, String)] {
        let tokens = raw.lowercased().split { !$0.isLetter && !$0.isNumber }.map(String.init).filter { !$0.isEmpty }
        guard !tokens.isEmpty else { return [] }
        let match = tokens.enumerated().map { index, token in
            index == tokens.count - 1 ? "\"\(token)\"*" : "\"\(token)\""
        }.joined(separator: " ")
        var hits: [(String, Int, Int, Int, String)] = []
        hits += searchRows(scripture, """
            SELECT v.translation, v.book, v.chapter, v.verse, v.text
            FROM verses_fts JOIN verses v ON v.id = verses_fts.rowid
            WHERE verses_fts MATCH ? ORDER BY rank LIMIT 30
            """, match).map { ($0.0.uppercased(), $0.1, $0.2, $0.3, $0.4) }
        hits += searchRows(scripture, """
            SELECT o.lang, o.book, o.chapter, o.verse, o.text
            FROM originals_fts JOIN originals o ON o.id = originals_fts.rowid
            WHERE originals_fts MATCH ? ORDER BY rank LIMIT 20
            """, match).map { row in
                let kind = row.0 == "grc" ? "Greek" : row.0 == "heb" ? "Hebrew" : row.0 == "lxx" ? "LXX" : row.0
                return (kind, row.1, row.2, row.3, row.4)
            }
        return hits
    }

    public func searchMiller(_ raw: String, limit: Int = 30) -> [(Int, Int, Int, String)] {
        let needle = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !needle.isEmpty else { return [] }
        return notes.compactMap { key, note in
            guard note.english.range(of: needle, options: .caseInsensitive) != nil else { return nil }
            let book = key / 1_000_000
            let chapter = (key / 1_000) % 1_000
            let verse = key % 1_000
            return (book, chapter, verse, note.english)
        }
        .sorted { lhs, rhs in
            if lhs.0 != rhs.0 { return lhs.0 < rhs.0 }
            if lhs.1 != rhs.1 { return lhs.1 < rhs.1 }
            return lhs.2 < rhs.2
        }
        .prefix(limit)
        .map { $0 }
    }

    public func words(lang: String, book: Int, chapter: Int, verse: Int) -> [WordHit] {
        let table = lang == "heb" ? "hword" : "gword"
        let bcv = book * 65536 + chapter * 256 + verse
        let strongLang = lang == "heb" ? "H" : "G"
        var out: [WordHit] = []
        var stmt: OpaquePointer?
        let sql = """
        SELECT l.text, w.strong, s.gloss, s.definition
        FROM \(table) w
        JOIN lemma l ON l.id = w.lemma
        LEFT JOIN strong s ON s.lang = ? AND s.num = w.strong
        WHERE w.bcv=? ORDER BY w.pos
        """
        sqlite3_prepare_v2(study, sql, -1, &stmt, nil)
        sqlite3_bind_text(stmt, 1, strongLang, -1, unsafeBitCast(-1, to: sqlite3_destructor_type.self))
        sqlite3_bind_int(stmt, 2, Int32(bcv))
        while sqlite3_step(stmt) == SQLITE_ROW {
            out.append(WordHit(
                lemma: column(stmt, 0),
                strong: Int(sqlite3_column_int(stmt, 1)),
                gloss: column(stmt, 2),
                definition: column(stmt, 3)
            ))
        }
        sqlite3_finalize(stmt)
        return out
    }

    private func searchRows(_ db: OpaquePointer?, _ sql: String, _ match: String) -> [(String, Int, Int, Int, String)] {
        var stmt: OpaquePointer?
        sqlite3_prepare_v2(db, sql, -1, &stmt, nil)
        sqlite3_bind_text(stmt, 1, match, -1, unsafeBitCast(-1, to: sqlite3_destructor_type.self))
        var out: [(String, Int, Int, Int, String)] = []
        while sqlite3_step(stmt) == SQLITE_ROW {
            out.append((column(stmt, 0), Int(sqlite3_column_int(stmt, 1)), Int(sqlite3_column_int(stmt, 2)), Int(sqlite3_column_int(stmt, 3)), column(stmt, 4)))
        }
        sqlite3_finalize(stmt)
        return out
    }

    private func query(_ db: OpaquePointer?, _ sql: String, _ args: [Any]) -> [(Int, String)] {
        var stmt: OpaquePointer?
        sqlite3_prepare_v2(db, sql, -1, &stmt, nil)
        for (index, arg) in args.enumerated() {
            if let text = arg as? String {
                sqlite3_bind_text(stmt, Int32(index + 1), text, -1, unsafeBitCast(-1, to: sqlite3_destructor_type.self))
            } else if let number = arg as? Int {
                sqlite3_bind_int(stmt, Int32(index + 1), Int32(number))
            }
        }
        var out: [(Int, String)] = []
        while sqlite3_step(stmt) == SQLITE_ROW {
            out.append((Int(sqlite3_column_int(stmt, 0)), column(stmt, 1)))
        }
        sqlite3_finalize(stmt)
        return out
    }

    private func column(_ stmt: OpaquePointer?, _ index: Int32) -> String {
        guard let pointer = sqlite3_column_text(stmt, index) else { return "" }
        return String(cString: pointer)
    }

    private static func key(_ book: Int, _ chapter: Int, _ verse: Int) -> Int {
        book * 1_000_000 + chapter * 1_000 + verse
    }

    private static func decodeNotes(_ data: Data) throws -> [Int: StudyNote] {
        let rows = try JSONSerialization.jsonObject(with: data) as? [[String: Any]] ?? []
        var out: [Int: StudyNote] = [:]
        for row in rows {
            let book = row["b"] as? Int ?? 0
            let chapter = row["c"] as? Int ?? 0
            let verse = row["v"] as? Int ?? 0
            out[key(book, chapter, verse)] = StudyNote(
                english: row["e"] as? String ?? "",
                original: row["o"] as? String ?? "",
                variants: row["a"] as? String ?? "",
                parallels: row["p"] as? String ?? "",
                historical: row["h"] as? String ?? ""
            )
        }
        return out
    }
}

public enum LibraryError: Error {
    case open(String)
    case data
}

func gunzip(_ data: Data) throws -> Data {
    var stream = z_stream()
    var status = inflateInit2_(&stream, 15 + 32, ZLIB_VERSION, Int32(MemoryLayout<z_stream>.size))
    guard status == Z_OK else { throw LibraryError.data }
    defer { inflateEnd(&stream) }
    var output = Data()
    let chunk = 64 * 1024
    try data.withUnsafeBytes { raw in
        stream.next_in = UnsafeMutablePointer<Bytef>(mutating: raw.bindMemory(to: Bytef.self).baseAddress)
        stream.avail_in = uInt(data.count)
        var buffer = [UInt8](repeating: 0, count: chunk)
        repeat {
            status = buffer.withUnsafeMutableBytes { out in
                stream.next_out = out.bindMemory(to: Bytef.self).baseAddress
                stream.avail_out = uInt(chunk)
                return inflate(&stream, Z_NO_FLUSH)
            }
            let produced = chunk - Int(stream.avail_out)
            output.append(buffer, count: produced)
        } while status == Z_OK
    }
    guard status == Z_STREAM_END else { throw LibraryError.data }
    return output
}

enum StudyBundle {
    static func install(_ data: Data, to url: URL) throws {
        var cursor = 0
        func take(_ count: Int) -> Data {
            let slice = data.subdata(in: cursor..<(cursor + count))
            cursor += count
            return slice
        }
        func u32() -> Int {
            let bytes = take(4)
            return Int(bytes[0]) | Int(bytes[1]) << 8 | Int(bytes[2]) << 16 | Int(bytes[3]) << 24
        }
        func u16() -> Int {
            let bytes = take(2)
            return Int(bytes[0]) | Int(bytes[1]) << 8
        }
        func text() -> String {
            let size = u16()
            return String(data: take(size), encoding: .utf8) ?? ""
        }
        guard String(data: take(4), encoding: .ascii) == "MFS1" else { throw LibraryError.data }
        var db: OpaquePointer?
        sqlite3_open(url.path, &db)
        sqlite3_exec(db, "BEGIN", nil, nil, nil)
        sqlite3_exec(db, "CREATE TABLE xref (src INTEGER NOT NULL, dst INTEGER NOT NULL, votes INTEGER NOT NULL)", nil, nil, nil)
        sqlite3_exec(db, "CREATE TABLE gword (bcv INTEGER NOT NULL, pos INTEGER NOT NULL, strong INTEGER NOT NULL, lemma INTEGER NOT NULL, morph INTEGER NOT NULL)", nil, nil, nil)
        sqlite3_exec(db, "CREATE TABLE hword (bcv INTEGER NOT NULL, pos INTEGER NOT NULL, strong INTEGER NOT NULL, lemma INTEGER NOT NULL, morph INTEGER NOT NULL)", nil, nil, nil)
        sqlite3_exec(db, "CREATE TABLE lemma (id INTEGER PRIMARY KEY, text TEXT NOT NULL)", nil, nil, nil)
        sqlite3_exec(db, "CREATE TABLE morph (id INTEGER PRIMARY KEY, text TEXT NOT NULL)", nil, nil, nil)
        sqlite3_exec(db, "CREATE TABLE strong (lang TEXT NOT NULL, num INTEGER NOT NULL, lemma TEXT NOT NULL, gloss TEXT NOT NULL, definition TEXT NOT NULL, PRIMARY KEY (lang, num))", nil, nil, nil)
        let refs = u32()
        for _ in 0..<refs {
            let src = u32(); let dst = u32(); let votes = u16()
            sqlite3_exec(db, "INSERT INTO xref VALUES (\(src),\(dst),\(votes))", nil, nil, nil)
        }
        for table in ["gword", "hword"] {
            let count = u32()
            for _ in 0..<count {
                sqlite3_exec(db, "INSERT INTO \(table) VALUES (\(u32()),\(u16()),\(u16()),\(u16()),\(u16()))", nil, nil, nil)
            }
        }
        for table in ["lemma", "morph"] {
            let count = u32()
            for index in 0..<count {
                let value = text().replacingOccurrences(of: "'", with: "''")
                sqlite3_exec(db, "INSERT INTO \(table) VALUES (\(index + 1),'\(value)')", nil, nil, nil)
            }
        }
        let lexemes = u32()
        for _ in 0..<lexemes {
            let lang = String(data: take(1), encoding: .ascii) ?? ""
            let num = u16()
            let lemma = text().replacingOccurrences(of: "'", with: "''")
            let gloss = text().replacingOccurrences(of: "'", with: "''")
            let definition = text().replacingOccurrences(of: "'", with: "''")
            sqlite3_exec(db, "INSERT INTO strong VALUES ('\(lang)',\(num),'\(lemma)','\(gloss)','\(definition)')", nil, nil, nil)
        }
        sqlite3_exec(db, "CREATE INDEX xref_src ON xref(src)", nil, nil, nil)
        sqlite3_exec(db, "CREATE INDEX gword_bcv ON gword(bcv)", nil, nil, nil)
        sqlite3_exec(db, "CREATE INDEX hword_bcv ON hword(bcv)", nil, nil, nil)
        sqlite3_exec(db, "COMMIT", nil, nil, nil)
        sqlite3_close(db)
    }
}
