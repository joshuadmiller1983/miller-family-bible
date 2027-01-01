import Foundation

enum ScreenshotLaunch {
    static var scene: String? {
        let args = ProcessInfo.processInfo.arguments
        if let index = args.firstIndex(of: "-MFBScreenshot"), args.indices.contains(index + 1) {
            return args[index + 1]
        }
        let env = ProcessInfo.processInfo.environment["MFB_SCREENSHOT"] ?? ""
        return env.isEmpty ? nil : env
    }

    static var initialPath: [Route] {
        switch scene {
        case "read":
            return [.read]
        case "listen":
            return [.listen]
        case "more":
            return [.more]
        case "verse", "reader":
            return [.reader(1, 1, 1)]
        default:
            return []
        }
    }

    static var opensVerseSheet: Bool {
        scene == "verse"
    }
}
