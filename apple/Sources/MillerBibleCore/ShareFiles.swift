import Foundation

public enum ShareFiles {
    public static func qrFits(_ text: String) -> Bool {
        text.utf8.count <= 1200
    }

    public static func notesJSON(author: String, notes: [(Int, Int, Int, String)]) -> String {
        let items = notes.map { note in
            "{\"bookId\":\(note.0),\"chapter\":\(note.1),\"verse\":\(note.2),\"body\":\(quote(note.3))}"
        }.joined(separator: ",")
        return "{\"format\":\"miller-family-bible-shared-notes\",\"version\":1,\"author\":\(quote(author)),\"notes\":[\(items)]}"
    }

    public static func planJSON(name: String, creator: String, days: [String]) -> String {
        let body = days.map { "{\"label\":\(quote($0)),\"passages\":[\(quote($0))]}" }.joined(separator: ",")
        return "{\"format\":\"miller-family-bible-plan\",\"version\":1,\"name\":\(quote(name)),\"creator\":\(quote(creator)),\"days\":[\(body)]}"
    }

    public static func parsePlan(_ text: String) -> (String, String, [String])? {
        guard text.contains("miller-family-bible-plan"),
              let data = text.data(using: .utf8),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return nil }
        let name = json["name"] as? String ?? "Shared plan"
        let creator = json["creator"] as? String ?? ""
        let days = (json["days"] as? [[String: Any]] ?? []).flatMap { day in
            (day["passages"] as? [String]) ?? [day["label"] as? String ?? ""]
        }.filter { !$0.isEmpty }
        return (name, creator, days)
    }

    public static func parseNotes(_ text: String) -> (String, [(Int, Int, Int, String)])? {
        guard text.contains("miller-family-bible-shared-notes"),
              let data = text.data(using: .utf8),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return nil }
        let author = json["author"] as? String ?? "Someone"
        let notes = (json["notes"] as? [[String: Any]] ?? []).compactMap { row -> (Int, Int, Int, String)? in
            guard let book = row["bookId"] as? Int, let chapter = row["chapter"] as? Int, let verse = row["verse"] as? Int else { return nil }
            return (book, chapter, verse, row["body"] as? String ?? "")
        }
        return (author, notes)
    }

    private static func quote(_ value: String) -> String {
        let escaped = value
            .replacingOccurrences(of: "\\", with: "\\\\")
            .replacingOccurrences(of: "\"", with: "\\\"")
            .replacingOccurrences(of: "\n", with: "\\n")
        return "\"\(escaped)\""
    }
}
