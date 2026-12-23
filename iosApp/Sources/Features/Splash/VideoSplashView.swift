import SwiftUI
import AVKit

/// Khớp 1:1 VideoSplashScreen.kt (nền đen tuyệt đối, tối đa 3.8 giây)
struct VideoSplashView: View {
    let onFinished: () -> Void
    @State private var player: AVPlayer?
    @State private var finished = false

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()
            if let player {
                VideoPlayer(player: player)
                    .disabled(true)
                    .ignoresSafeArea()
            } else {
                VStack(spacing: 14) {
                    Image("app_icon_forestry")
                        .resizable()
                        .scaledToFill()
                        .frame(width: 96, height: 96)
                        .clipShape(Circle())
                    Text("BẢO VỆ RỪNG")
                        .font(.system(size: 24, weight: .black))
                        .tracking(1.2)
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
                ) { _ in finishOnce() }
                av.play()
                DispatchQueue.main.asyncAfter(deadline: .now() + 3.8) { finishOnce() }
            } else {
                DispatchQueue.main.asyncAfter(deadline: .now() + 1.2) { finishOnce() }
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
