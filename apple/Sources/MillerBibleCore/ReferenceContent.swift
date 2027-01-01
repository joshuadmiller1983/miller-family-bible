import Foundation

public struct ReferenceLine: Hashable, Sendable {
    public var title: String
    public var body: String
    public var reference: String
    public init(title: String = "", body: String = "", reference: String = "") {
        self.title = title
        self.body = body
        self.reference = reference
    }
}

public enum ReferenceContent {
    public static func sections(id: String, json: [String: Any]) -> [String] {
        switch id {
        case "words":
            return (json["sections"] as? [[String: Any]] ?? []).compactMap { $0["title"] as? String }
        case "beings":
            let groups = (json["types"] as? [[String: Any]] ?? []).compactMap { $0["group"] as? String }
            var seen: [String] = ["God"]
            for group in groups where !seen.contains(group) { seen.append(group) }
            seen.append("Named beings")
            return seen
        case "realms":
            return (json["groups"] as? [[String: Any]] ?? []).compactMap { $0["title"] as? String }
        case "festivals":
            return ["Introduction"] + (json["groups"] as? [[String: Any]] ?? []).compactMap { $0["title"] as? String }
        default:
            let phases = (json["phases"] as? [[String: Any]] ?? []).compactMap { $0["title"] as? String }
            return phases + ["Witness statements"]
        }
    }

    public static func lines(id: String, json: [String: Any], section: String, links: [Int: [String]] = [:]) -> [ReferenceLine] {
        var out: [ReferenceLine] = []
        if let note = json["divineNameNote"] as? String, !note.isEmpty {
            out.append(ReferenceLine(body: note))
        }
        switch id {
        case "words":
            for block in json["sections"] as? [[String: Any]] ?? [] where (block["title"] as? String) == section {
                for entry in block["entries"] as? [[String: Any]] ?? [] {
                    out.append(ReferenceLine(title: entry["title"] as? String ?? "", reference: entry["reference"] as? String ?? ""))
                    if let setting = entry["setting"] as? String, !setting.isEmpty { out.append(ReferenceLine(body: setting)) }
                    for quote in entry["quotes"] as? [[String: Any]] ?? [] {
                        out.append(ReferenceLine(body: quote["quote"] as? String ?? ""))
                    }
                }
            }
        case "beings":
            if section == "God", let god = json["god"] as? [String: Any] {
                out.append(ReferenceLine(body: god["note"] as? String ?? ""))
                for point in god["points"] as? [[String: Any]] ?? [] {
                    out.append(ReferenceLine(body: point["text"] as? String ?? ""))
                    for ref in point["refs"] as? [[String: Any]] ?? [] {
                        out.append(ReferenceLine(body: ref["quote"] as? String ?? "", reference: ref["reference"] as? String ?? ""))
                    }
                }
            } else {
                let list = section == "Named beings" ? json["namedBeings"] as? [[String: Any]] ?? [] : json["types"] as? [[String: Any]] ?? []
                for item in list where section == "Named beings" || (item["group"] as? String) == section {
                    out += entry(item)
                }
            }
        case "realms":
            for item in json["realms"] as? [[String: Any]] ?? [] where (item["group"] as? String) == section {
                out += entry(item)
            }
        case "festivals":
            if section == "Introduction", let intro = json["intro"] as? [String: Any] {
                out.append(ReferenceLine(title: intro["title"] as? String ?? "", body: intro["note"] as? String ?? ""))
                for point in intro["points"] as? [[String: Any]] ?? [] {
                    out.append(ReferenceLine(body: point["text"] as? String ?? ""))
                    for ref in point["refs"] as? [[String: Any]] ?? [] {
                        out.append(ReferenceLine(body: ref["quote"] as? String ?? "", reference: ref["reference"] as? String ?? ""))
                    }
                }
            } else {
                for item in json["entries"] as? [[String: Any]] ?? [] where (item["group"] as? String) == section {
                    out.append(ReferenceLine(title: item["name"] as? String ?? "", body: item["description"] as? String ?? ""))
                    if let when = item["when"] as? String, !when.isEmpty { out.append(ReferenceLine(body: "When: \(when)")) }
                    if let done = item["whatWasDone"] as? String, !done.isEmpty { out.append(ReferenceLine(body: done)) }
                    if let meaning = item["meaning"] as? String, !meaning.isEmpty { out.append(ReferenceLine(body: meaning)) }
                    for ref in (item["refs"] as? [[String: Any]]) ?? (item["keyPassages"] as? [[String: Any]]) ?? [] {
                        out.append(ReferenceLine(body: ref["quote"] as? String ?? "", reference: ref["reference"] as? String ?? ""))
                    }
                }
            }
        default:
            if section == "Witness statements" {
                for item in json["discrepancies"] as? [[String: Any]] ?? [] {
                    out.append(ReferenceLine(title: item["title"] as? String ?? "", body: item["issue"] as? String ?? ""))
                    for statement in item["statements"] as? [[String: Any]] ?? [] {
                        out.append(ReferenceLine(body: statement["witness"] as? String ?? ""))
                        for ref in statement["references"] as? [[String: Any]] ?? [] {
                            out.append(ReferenceLine(reference: ref["reference"] as? String ?? ""))
                        }
                    }
                }
            } else {
                for event in json["events"] as? [[String: Any]] ?? [] where (event["phaseTitle"] as? String) == section {
                    let order = event["order"] as? Int ?? 0
                    out.append(ReferenceLine(title: "\(order). \(event["title"] as? String ?? "")", body: event["note"] as? String ?? ""))
                    for witness in event["witnesses"] as? [[String: Any]] ?? [] {
                        out.append(ReferenceLine(reference: witness["reference"] as? String ?? ""))
                    }
                    for title in links[order] ?? [] {
                        out.append(ReferenceLine(body: "Words of Christ: \(title)"))
                    }
                }
            }
        }
        return out
    }

    private static func entry(_ item: [String: Any]) -> [ReferenceLine] {
        var out = [ReferenceLine(title: item["name"] as? String ?? "", body: item["description"] as? String ?? "")]
        if let notes = item["notes"] as? String, !notes.isEmpty { out.append(ReferenceLine(body: notes)) }
        for ref in item["refs"] as? [[String: Any]] ?? [] {
            out.append(ReferenceLine(body: ref["quote"] as? String ?? "", reference: ref["reference"] as? String ?? ""))
        }
        return out
    }
}
