import SwiftUI
import MillerBibleCore

struct RootView: View {
    @EnvironmentObject var model: AppModel
    @State private var path: [Route] = ScreenshotLaunch.initialPath

    var body: some View {
        NavigationStack(path: $path) {
            Group {
                if !model.error.isEmpty {
                    Text(model.error)
                } else if !model.ready {
                    ProgressView("Opening the Bible")
                } else {
                    HomeView(path: $path)
                }
            }
            .navigationDestination(for: Route.self) { route in
                switch route {
                case .read: BookListView(listen: false, path: $path)
                case .listen: BookListView(listen: true, path: $path)
                case .more: MoreView(path: $path)
                case .reader(let book, let chapter, let verse): ReaderView(book: book, chapter: chapter, verse: verse, path: $path)
                case .compare(let book, let chapter): CompareView(book: book, chapter: chapter)
                case .reference: ReferenceIndexView(path: $path)
                case .referenceBook(let id): ReferenceBookView(id: id)
                case .studies: StudiesView()
                case .sermons: SermonsView(path: $path)
                case .sermon(let id): SermonDetailView(id: id)
                case .plans: PlansView(path: $path)
                case .guided: GuidedListView(path: $path)
                case .guidedPlan(let id): GuidedPlanView(id: id, path: $path)
                case .settings: SettingsView()
                case .help: ListenHelpView()
                case .marks: MarksView(path: $path)
                case .search: SearchView(path: $path)
                case .word(let lang, let book, let chapter, let verse): WordListView(lang: lang, book: book, chapter: chapter, verse: verse)
                }
            }
        }
        .safeAreaInset(edge: .top) {
            if model.listening {
                Button("Stop") { model.stop() }
                    .buttonStyle(.borderedProminent)
                    .padding(8)
            }
        }
        .alert("Listen could not start", isPresented: Binding(
            get: { !model.listenFailure.isEmpty },
            set: { if !$0 { model.listenFailure = "" } }
        )) {
            Button("Open speech settings") { model.listenFailure = ""; openSpeechSettings() }
            Button("Listen in English") {
                if let place = model.pendingListen {
                    model.listenFailure = ""
                    model.speak(book: place.bookId, chapter: place.chapter, verse: place.verse, original: false)
                }
            }
            Button("Close", role: .cancel) { model.listenFailure = "" }
        } message: {
            Text(model.listenFailure)
        }
        .sheet(isPresented: Binding(get: { !model.qrText.isEmpty }, set: { if !$0 { model.qrText = "" } })) {
            QRSheet(text: model.qrText)
        }
        .sheet(item: Binding(
            get: { model.peek.map { PeekItem(place: $0) } },
            set: { model.peek = $0?.place }
        )) { item in
            VersePeekView(place: item.place)
        }
    }
}

struct PeekItem: Identifiable {
    var place: ScripturePlace
    var id: String { "\(place.bookId)-\(place.chapter)-\(place.verse)" }
}

func openSpeechSettings() {
    #if canImport(UIKit)
    if let url = URL(string: UIApplication.openSettingsURLString) {
        UIApplication.shared.open(url)
    }
    #elseif canImport(AppKit)
    if let url = URL(string: "x-apple.systempreferences:com.apple.preference.universalaccess") {
        NSWorkspace.shared.open(url)
    }
    #endif
}

struct QRSheet: View {
    let text: String
    var body: some View {
        VStack(spacing: 16) {
            Text("QR code")
            if let image = qrCGImage(text) {
                Image(decorative: image, scale: 1)
                    .interpolation(.none)
                    .resizable()
                    .scaledToFit()
                    .frame(width: 240, height: 240)
            } else {
                Text("The QR code could not be made.")
            }
            Text(text).font(.footnote).lineLimit(4)
        }
        .padding()
    }
}

func qrCGImage(_ text: String) -> CGImage? {
    let data = Data(text.utf8)
    guard let filter = CIFilter(name: "CIQRCodeGenerator") else { return nil }
    filter.setValue(data, forKey: "inputMessage")
    filter.setValue("M", forKey: "inputCorrectionLevel")
    guard let output = filter.outputImage else { return nil }
    let scaled = output.transformed(by: CGAffineTransform(scaleX: 8, y: 8))
    return CIContext().createCGImage(scaled, from: scaled.extent)
}

#if canImport(UIKit)
import UIKit
#endif
#if canImport(AppKit)
import AppKit
#endif
import CoreImage

enum Route: Hashable {
    case read, listen, more
    case reader(Int, Int, Int)
    case compare(Int, Int)
    case reference, referenceBook(String)
    case studies, sermons, sermon(String), plans, guided, guidedPlan(String)
    case settings, help, marks, search
    case word(String, Int, Int, Int)
}
