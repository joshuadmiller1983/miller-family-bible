import Foundation

public struct ScripturePlace: Hashable, Sendable {
    public var bookId: Int
    public var chapter: Int
    public var verse: Int
    public init(bookId: Int, chapter: Int, verse: Int = 1) {
        self.bookId = bookId
        self.chapter = chapter
        self.verse = verse
    }
}

public enum ReferenceJump {
    public static func parse(_ raw: String) -> ScripturePlace? {
        let text = raw.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !text.isEmpty else { return nil }
        let books = BibleBooks.all.sorted { ($0.aliases.first?.count ?? 0) > ($1.aliases.first?.count ?? 0) }
        for book in books {
            for alias in book.aliases.sorted(by: { $0.count > $1.count }) {
                guard text.hasPrefix(alias) else { continue }
                let rest = text.dropFirst(alias.count).trimmingCharacters(in: .whitespaces)
                let parts = rest.split { !$0.isNumber }.compactMap { Int($0) }
                guard let chapter = parts.first, chapter >= 1, chapter <= book.chapters else { continue }
                let verse = parts.count > 1 ? parts[1] : 1
                return ScripturePlace(bookId: book.id, chapter: chapter, verse: max(verse, 1))
            }
        }
        return nil
    }
}
