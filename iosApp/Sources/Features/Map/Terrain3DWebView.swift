import SwiftUI
import WebKit

/// Tái sử dụng trực tiếp terrain_3d.html + maplibre-gl.js từ Android assets
struct Terrain3DWebView: UIViewRepresentable {
    let centerLat: Double
    let centerLon: Double

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.preferences.setValue(true, forKey: "allowFileAccessFromFileURLs")
        let webView = WKWebView(frame: .zero, configuration: config)
        webView.scrollView.isScrollEnabled = false
        if let htmlURL = Bundle.main.url(forResource: "terrain_3d", withExtension: "html") {
            webView.loadFileURL(htmlURL, allowingReadAccessTo: htmlURL.deletingLastPathComponent())
        }
        return webView
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {
        let js = String(format: "if (window.updateCenter) { window.updateCenter(%.6f, %.6f); }", centerLat, centerLon)
        uiView.evaluateJavaScript(js, completionHandler: nil)
    }
}
