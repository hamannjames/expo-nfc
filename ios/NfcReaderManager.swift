import Foundation
import CoreNFC

class NfcReaderManager: NSObject, NFCTagReaderSessionDelegate {

    private var session: NFCTagReaderSession?

    var onTagDiscovered: (([String: Any]) -> Void)?
    var onSessionInvalidated: ((Error) -> Void)?
    var onSessionStarted: (() -> Void)?

    var isSupported: Bool {
        NFCTagReaderSession.readingAvailable
    }

    var isEnabled: Bool {
        NFCTagReaderSession.readingAvailable
    }

    var isSessionActive: Bool {
        session != nil
    }

    func startSession() throws {
        guard isSupported else {
            throw NfcError.notSupported
        }

        guard session == nil else {
            return
        }

        guard let readerSession = NFCTagReaderSession(
            pollingOption: [.iso14443, .iso15693],
            delegate: self,
            queue: .main
        ) else {
            throw NfcError.sessionCreationFailed
        }

        readerSession.alertMessage = "Hold your iPhone near an NFC tag."

        session = readerSession

        readerSession.begin()
    }

    func stopSession() {
        session?.invalidate()
    }

    func tagReaderSessionDidBecomeActive(
        _ session: NFCTagReaderSession
    ) {
        onSessionStarted?()
    }

    func tagReaderSession(
        _ session: NFCTagReaderSession,
        didInvalidateWithError error: Error
    ) {
        guard self.session === session else {
            return
        }

        self.session = nil

        onSessionInvalidated?(error)
    }

    func tagReaderSession(
        _ session: NFCTagReaderSession,
        didDetect tags: [NFCTag]
    ) {
        guard self.session === session else {
            return
        }

        guard tags.count == 1, let tag = tags.first else {
            session.alertMessage = "Present only one NFC tag."
            session.restartPolling()
            return
        }

        guard let tagData = getTagData(tag) else {
            session.restartPolling()
            return
        }

        session.connect(to: tag) { [weak self] error in
            guard let self = self,
                self.session === session else {
                return
            }

            if error != nil {
                session.restartPolling()
                return
            }

            self.onTagDiscovered?(tagData)

            session.alertMessage = "Tag scanned. Remove tag."

            self.waitForTagRemoval(tag, session: session)
        }
    }

    private func getTagData(_ tag: NFCTag) -> [String: Any]? {
        let identifier: Data
        let technologies: [String]

        switch tag {
        case .miFare(let tag):
            identifier = tag.identifier
            technologies = ["Mifare"]

        case .iso7816(let tag):
            identifier = tag.identifier
            technologies = ["Iso7816"]

        case .iso15693(let tag):
            identifier = tag.identifier
            technologies = ["Iso15693"]

        case .feliCa(let tag):
            identifier = tag.currentIDm
            technologies = ["Felica"]

        @unknown default:
            return nil
        }

        let id = identifier.map {
            String(format: "%02X", $0)
        }.joined()

        return [
            "id": id,
            "technologies": technologies
        ]
    }

    private func isTagAvailable(_ tag: NFCTag) -> Bool {
        switch tag {
        case .miFare(let tag):
            return tag.isAvailable

        case .iso7816(let tag):
            return tag.isAvailable

        case .iso15693(let tag):
            return tag.isAvailable

        case .feliCa(let tag):
            return tag.isAvailable

        @unknown default:
            return false
        }
    }

    private func waitForTagRemoval(
        _ tag: NFCTag,
        session: NFCTagReaderSession
    ) {
        guard self.session === session else {
            return
        }

        if !isTagAvailable(tag) {
            session.alertMessage = "Ready to scan next tag."
            session.restartPolling()
            return
        }

        DispatchQueue.main.asyncAfter(
            deadline: .now() + .milliseconds(200)
        ) { [weak self] in
            self?.waitForTagRemoval(tag, session: session)
        }
    }
}

enum NfcError: LocalizedError {
    case notSupported
    case sessionCreationFailed

    var errorDescription: String? {
        switch self {
        case .notSupported:
            return "NFC scanning is not supported on this device."

        case .sessionCreationFailed:
            return "Unable to create an NFC reader session."
        }
    }
}