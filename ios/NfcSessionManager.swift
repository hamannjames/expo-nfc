import CoreNFC
import Foundation

class NfcSessionManager: NSObject, NFCTagReaderSessionDelegate {

    private enum SessionMode {
        case scan
        case read
        case write(NFCNDEFMessage)
    }

    private enum SessionResult {
        case read(NFCNDEFMessage)
        case write
    }

    private var session: NFCTagReaderSession?
    private var mode: SessionMode = .scan
    private var isInvalidating = false
    private var isProcessingTag = false

    private var sessionCompletion: ((Result<SessionResult, Error>) -> Void)?
    private var pendingSessionResult: Result<SessionResult, Error>?

    var onTagDiscovered: (([String: Any]) -> Void)?
    var onSessionInvalidated: ((Error) -> Void)?
    var onSessionStarted: (() -> Void)?
    var onSessionStateChanged: (() -> Void)?

    // Is supported and is enabled return same value. Keeping both methods to be consistent with Android API
    var isSupported: Bool {
        NFCTagReaderSession.readingAvailable
    }

    // Is supported and is enabled return same value. Keeping both methods to be consistent with Android API
    var isEnabled: Bool {
        NFCTagReaderSession.readingAvailable
    }

    var isSessionActive: Bool {
        session != nil
    }

    private func beginSession(mode: SessionMode) throws {
        guard isSupported else {
            throw NfcError.notSupported
        }

        guard session == nil else {
            throw NfcError.sessionAlreadyActive
        }

        guard
            let readerSession = NFCTagReaderSession(
                pollingOption: [.iso14443, .iso15693],
                delegate: self,
                queue: .main
            )
        else {
            throw NfcError.sessionCreationFailed
        }

        self.mode = mode

        switch mode {
        case .scan:
            readerSession.alertMessage =
                "Hold your iPhone near an NFC tag."

        case .read:
            readerSession.alertMessage =
                "Hold your iPhone near the NFC tag to read."

        case .write:
            readerSession.alertMessage =
                "Hold your iPhone near the NFC tag to write."
        }

        session = readerSession

        readerSession.begin()
    }

    func startSession() throws {
        if session != nil {
            if case .scan = mode, !isInvalidating {
                return
            }

            throw NfcError.sessionAlreadyActive
        }

        try beginSession(mode: .scan)
    }

    func writeNDEF(
        _ message: NFCNDEFMessage,
        completion: @escaping (Result<Void, Error>) -> Void
    ) throws {
        guard session == nil else {
            throw NfcError.sessionAlreadyActive
        }

        sessionCompletion = { result in
            switch result {
            case .success(.write):
                completion(.success(()))

            case .success(.read(_)):
                completion(.failure(NfcError.unexpectedSessionResult))

            case .failure(let error):
                completion(.failure(error))
            }
        }

        do {
            try beginSession(mode: .write(message))
        } catch {
            sessionCompletion = nil
            throw error
        }
    }

    func readNDEF(
        completion: @escaping (Result<NFCNDEFMessage, Error>) -> Void
    ) throws {
        guard session == nil else {
            throw NfcError.sessionAlreadyActive
        }

        sessionCompletion = { result in
            switch result {
            case .success(.read(let message)):
                completion(.success(message))

            case .success(.write):
                completion(.failure(NfcError.unexpectedSessionResult))

            case .failure(let error):
                completion(.failure(error))
            }
        }

        do {
            try beginSession(mode: .read)
        } catch {
            sessionCompletion = nil
            throw error
        }
    }

    func stopSession() {
        invalidateSession()
    }

    func tagReaderSessionDidBecomeActive(
        _ session: NFCTagReaderSession
    ) {
        guard isCurrentSession(session) else {
            return
        }

        onSessionStarted?()
        onSessionStateChanged?()
    }

    func tagReaderSession(
        _ session: NFCTagReaderSession,
        didInvalidateWithError error: Error
    ) {
        guard self.session === session else {
            return
        }

        let completion = sessionCompletion
        let result = pendingSessionResult ?? .failure(error)

        self.session = nil
        self.mode = .scan
        self.sessionCompletion = nil
        self.pendingSessionResult = nil
        self.isInvalidating = false
        self.isProcessingTag = false

        onSessionInvalidated?(error)
        onSessionStateChanged?()

        completion?(result)
    }

    func tagReaderSession(
        _ session: NFCTagReaderSession,
        didDetect tags: [NFCTag]
    ) {
        guard isCurrentSession(session), !isProcessingTag else {
            return
        }

        guard tags.count == 1, let tag = tags.first else {
            session.alertMessage = "Present only one NFC tag."
            restartPolling(session)
            return
        }

        isProcessingTag = true

        session.connect(to: tag) { [weak self] error in
            guard let self = self,
                self.isCurrentSession(session)
            else {
                return
            }

            if error != nil {
                self.restartPolling(session)
                return
            }

            switch self.mode {
            case .scan:
                self.handleScan(tag, session: session)

            case .read:
                self.handleRead(tag, session: session)

            case .write(let message):
                self.handleWrite(
                    tag,
                    message: message,
                    session: session
                )
            }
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
            "technologies": technologies,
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
        guard isCurrentSession(session) else {
            return
        }

        if !isTagAvailable(tag) {
            session.alertMessage = "Ready to scan next tag."
            restartPolling(session)
            return
        }

        DispatchQueue.main.asyncAfter(
            deadline: .now() + .milliseconds(200)
        ) { [weak self] in
            self?.waitForTagRemoval(tag, session: session)
        }
    }

    private func handleScan(
        _ tag: NFCTag,
        session: NFCTagReaderSession
    ) {
        guard let tagData = getTagData(tag) else {
            restartPolling(session)
            return
        }

        onTagDiscovered?(tagData)

        guard isCurrentSession(session) else {
            return
        }

        session.alertMessage = "Tag scanned. Remove tag."

        waitForTagRemoval(tag, session: session)
    }

    private func getNdefTag(_ tag: NFCTag) -> NFCNDEFTag? {
        switch tag {
        case .miFare(let tag):
            return tag

        case .iso7816(let tag):
            return tag

        case .iso15693(let tag):
            return tag

        case .feliCa(let tag):
            return tag

        @unknown default:
            return nil
        }
    }

    private func handleWrite(
        _ tag: NFCTag,
        message: NFCNDEFMessage,
        session: NFCTagReaderSession
    ) {
        guard isOperationPending(session) else {
            return
        }

        guard let ndefTag = getNdefTag(tag) else {
            finishSession(.failure(NfcError.ndefNotSupported))
            return
        }

        ndefTag.queryNDEFStatus { [weak self] status, capacity, error in
            guard let self,
                self.isOperationPending(session)
            else {
                return
            }

            if let error = error {
                self.finishSession(.failure(error))
                return
            }

            switch status {
            case .notSupported:
                self.finishSession(
                    .failure(NfcError.ndefNotSupported)
                )
                return

            case .readOnly:
                self.finishSession(
                    .failure(NfcError.tagReadOnly)
                )
                return

            case .readWrite:
                break

            @unknown default:
                self.finishSession(
                    .failure(NfcError.ndefNotSupported)
                )
                return
            }

            guard message.length <= capacity else {
                self.finishSession(
                    .failure(NfcError.insufficientCapacity)
                )
                return
            }

            ndefTag.writeNDEF(message) { [weak self] error in
                guard let self = self,
                    self.isOperationPending(session)
                else {
                    return
                }

                if let error = error {
                    self.finishSession(.failure(error))
                    return
                }

                self.finishSession(.success(.write))
            }
        }
    }

    private func handleRead(
        _ tag: NFCTag,
        session: NFCTagReaderSession
    ) {
        guard isOperationPending(session) else {
            return
        }

        guard let ndefTag = getNdefTag(tag) else {
            finishSession(.failure(NfcError.ndefNotSupported))
            return
        }

        ndefTag.readNDEF { [weak self] message, error in
            guard let self,
                self.isOperationPending(session)
            else {
                return
            }

            if let error = error {
                self.finishSession(.failure(error))
                return
            }

            guard let message else {
                self.finishSession(.failure(NfcError.noNdefMessage))
                return
            }

            self.finishSession(.success(.read(message)))
        }
    }

    private func finishSession(_ result: Result<SessionResult, Error>) {
        guard let session,
            sessionCompletion != nil,
            pendingSessionResult == nil,
            !isInvalidating
        else {
            return
        }

        pendingSessionResult = result

        switch result {
        case .success(.write):
            session.alertMessage = "Tag written successfully."
            invalidateSession()

        case .success(.read(_)):
            session.alertMessage = "Tag read successfully."
            invalidateSession()

        case .failure(let error):
            invalidateSession(
                errorMessage: error.localizedDescription
            )
        }
    }

    private func isCurrentSession(
        _ session: NFCTagReaderSession
    ) -> Bool {
        self.session === session && !isInvalidating
    }

    private func invalidateSession(
        errorMessage: String? = nil
    ) {
        guard let session, !isInvalidating else {
            return
        }

        isInvalidating = true

        if let errorMessage {
            session.invalidate(errorMessage: errorMessage)
        } else {
            session.invalidate()
        }
    }

    private func restartPolling(
        _ session: NFCTagReaderSession
    ) {
        guard isCurrentSession(session) else {
            return
        }

        isProcessingTag = false
        session.restartPolling()
    }

    private func isOperationPending(
        _ session: NFCTagReaderSession
    ) -> Bool {
        isCurrentSession(session)
            && sessionCompletion != nil
            && pendingSessionResult == nil
    }
}
