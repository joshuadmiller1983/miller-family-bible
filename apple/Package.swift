// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "MillerBibleCore",
    platforms: [.iOS(.v16), .macOS(.v13)],
    products: [
        .library(name: "MillerBibleCore", targets: ["MillerBibleCore"]),
    ],
    targets: [
        .target(name: "MillerBibleCore", linkerSettings: [.linkedLibrary("sqlite3"), .linkedLibrary("z")]),
        .testTarget(name: "MillerBibleCoreTests", dependencies: ["MillerBibleCore"]),
    ]
)
