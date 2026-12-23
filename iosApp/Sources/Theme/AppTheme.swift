import SwiftUI

struct AppTheme {
    let colorScheme: ColorScheme

    var primary: Color { AppColors.forestGreenMain }
    var primaryContainer: Color { AppColors.forestGreenLight }
    var onPrimaryContainer: Color { AppColors.forestGreenDark }
    var secondary: Color { AppColors.earthBrown }
    var tertiary: Color { AppColors.mossGreen }
    var error: Color { AppColors.errorRed }

    var background: Color {
        colorScheme == .dark ? AppColors.onSurfaceDark : AppColors.surfaceLight
    }

    var surface: Color {
        colorScheme == .dark ? Color(hex: "#232622") : .white
    }

    var onSurface: Color {
        colorScheme == .dark ? .white : AppColors.onSurfaceDark
    }
}

private struct AppThemeKey: EnvironmentKey {
    static let defaultValue = AppTheme(colorScheme: .light)
}

extension EnvironmentValues {
    var appTheme: AppTheme {
        get { self[AppThemeKey.self] }
        set { self[AppThemeKey.self] = newValue }
    }
}
