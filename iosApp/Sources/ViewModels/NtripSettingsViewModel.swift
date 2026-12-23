import Foundation
import Combine

@MainActor
final class NtripSettingsViewModel: ObservableObject {
    private let prefs = UserPreferencesManager()
    let client = NtripClient()

    @Published var config: NtripConfig
    private var cancellables = Set<AnyCancellable>()

    init() {
        config = prefs.getNtripConfig()
        client.objectWillChange
            .sink { [weak self] _ in self?.objectWillChange.send() }
            .store(in: &cancellables)
    }

    func save() {
        prefs.saveNtripConfig(config)
    }

    func toggleConnection() {
        save()
        if client.status == .connected || client.status == .connecting {
            client.disconnect()
        } else {
            client.connect(config: config)
        }
    }
}
