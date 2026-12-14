import SwiftUI
import ComposeApp

/// Want to see / Booked / Seen as a menu button, like ReadingStatusMenu.
struct ShowStatusMenu: View {
    let status: ShowStatus?
    let onChange: (ShowStatus?) -> Void

    var body: some View {
        Menu {
            ForEach(AppModel.showStatuses, id: \.self) { option in
                Button {
                    onChange(option)
                } label: {
                    if option == status {
                        Label(option.label, systemImage: "checkmark")
                    } else {
                        Text(option.label)
                    }
                }
            }
            if status != nil {
                Button("Clear", role: .destructive) { onChange(nil) }
            }
        } label: {
            Label(status?.label ?? "Add to my shows", systemImage: status == nil ? "plus" : "checkmark")
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(.borderedProminent)
        .controlSize(.large)
        .accessibilityIdentifier("show-status")
    }
}
