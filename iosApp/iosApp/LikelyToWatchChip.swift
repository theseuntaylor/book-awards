import SwiftUI

/// Marks a curated pick; tertiary so it reads apart from your own status chip beside it.
struct LikelyToWatchChip: View {
    var body: some View {
        LabelChip(text: "Likely to watch", container: ThemeColor.tertiaryContainer, content: ThemeColor.onTertiaryContainer)
    }
}
