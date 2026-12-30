import Foundation

enum NfcError: LocalizedError {
    case notSupported
    case sessionCreationFailed
    case sessionAlreadyActive
    case ndefNotSupported
    case tagReadOnly
    case insufficientCapacity
    case invalidNdefMessage
    case invalidNdefRecord
    case unexpectedSessionResult
    case noNdefMessage

    var errorDescription: String? {
        switch self {
        case .notSupported:
            return "NFC scanning is not supported on this device."

        case .sessionCreationFailed:
            return "Unable to create an NFC reader session."

        case .sessionAlreadyActive:
            return "An NFC session is already active."

        case .ndefNotSupported:
            return "This tag does not support NDEF."

        case .tagReadOnly:
            return "This NFC tag is read-only."

        case .insufficientCapacity:
            return "The message exceeds the tag's storage capacity."

        case .invalidNdefMessage:
            return "The NDEF message must contain at least one record."

        case .invalidNdefRecord:
            return "The NDEF record has an invalid type name format."

        case .unexpectedSessionResult:
            return "The NFC session returned an unexpected result."

        case .noNdefMessage:
            return "No NDEF message found on the tag."
        }
    }
}
