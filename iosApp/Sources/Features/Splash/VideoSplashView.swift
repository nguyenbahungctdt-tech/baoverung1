import SwiftUI
import AVKit

struct VideoSplashView: View {
    let onFinished: () -> Void
    @State private var player: AVPlayer?
    @State private var finished = false

    var body: some View {
        ZStack {
            Color(hex: "#0F172A").ignoresSafeArea()
            if let player {
                VideoPlayer(player: player)
                    .disabled(true)
                    .ignoresSafeArea()
            } else {
                VStack(spacing: 16) {
                    Image(systemName: "tree.fill")
                        .font(.system(size: 64))
                        .foregroundColor(AppColors.navBarSelected)
                    Text("Bảo Vệ Rừng")
                        .font(AppTypography.displayLarge)
                        .foregroundColor(.white)
                }
            }
        }
        .onAppear {
            if let url = Bundle.main.url(forResource: "bvr_intro", withExtension: "mp4") {
                let av = AVPlayer(url: url)
                player = av
                NotificationCenter.default.addObserver(
                    forName: .AVPlayerItemDidPlayToEndTime,
                    object: av.currentItem,
                    queue: .main
                ) { _ in
                    finishOnce()
                }
                av.play()
                DispatchQueue.main.asyncAfter(deadline: .now() + 4.5) {
                    finishOnce()
                }
            } else {
                DispatchQueue.main.asyncAfter(deadline: .now() + 1.2) {
                    finishOnce()
                }
            }
        }
    }

    private func finishOnce() {
        guard !finished else { return }
        finished = true
        player?.pause()
        onFinished()
    }
}
