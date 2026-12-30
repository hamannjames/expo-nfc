import CoreNFC
import ExpoModulesCore

struct NdefRecordInput: Record {
    @Field var tnf: Int = 0
    @Field var type: [UInt8] = []
    @Field var id: [UInt8] = []
    @Field var payload: [UInt8] = []
}

struct NdefMessageInput: Record {
    @Field var records: [NdefRecordInput] = []
}

public class ExpoNfcModule: Module {
    private let reader = NfcSessionManager()

    public func definition() -> ModuleDefinition {
        Name("ExpoNfc")

        Events(
            "onTagDiscovered",
            "onSessionStarted",
            "onSessionStopped",
            "onSessionStateChanged"
        )

        OnCreate { [weak self] in
            guard let self = self else {
                return
            }

            self.reader.onTagDiscovered = { [weak self] tag in
                self?.sendEvent("onTagDiscovered", tag)
            }

            self.reader.onSessionStarted = { [weak self] in
                self?.sendEvent("onSessionStarted")
            }

            self.reader.onSessionStateChanged = { [weak self] in
                self?.sendEvent("onSessionStateChanged")
            }

            self.reader.onSessionInvalidated = { [weak self] error in
                self?.sendEvent(
                    "onSessionStopped",
                    [
                        "message": error.localizedDescription,
                        "code": (error as NSError).code,
                    ])
            }
        }

        Function("isSupported") {
            self.reader.isSupported
        }

        Function("isEnabled") {
            self.reader.isEnabled
        }

        Function("isSessionActive") {
            self.reader.isSessionActive
        }

        AsyncFunction("startSession") {
            try self.reader.startSession()
        }.runOnQueue(.main)

        AsyncFunction("stopSession") {
            self.reader.stopSession()
        }.runOnQueue(.main)

        AsyncFunction("writeNdef") { (message: NdefMessageInput, promise: Promise) in
            do {
                let ndefMessage = try self.createNdefMessage(message)

                try self.reader.writeNDEF(ndefMessage) { result in
                    switch result {
                    case .success:
                        promise.resolve(nil)

                    case .failure(let error):
                        promise.reject(
                            "NFC_WRITE_FAILED",
                            error.localizedDescription
                        )
                    }

                }
            } catch {
                promise.reject(
                    "NFC_WRITE_FAILED",
                    error.localizedDescription
                )
            }
        }.runOnQueue(.main)

        AsyncFunction("readNdef") { (promise: Promise) in
            do {
                try self.reader.readNDEF { result in
                    switch result {
                    case .success(let message):
                        promise.resolve(self.serializeNdefMessage(message))

                    case .failure(let error):
                        promise.reject(
                            "NFC_READ_FAILED",
                            error.localizedDescription
                        )
                    }
                }
            } catch {
                promise.reject(
                    "NFC_READ_FAILED",
                    error.localizedDescription
                )
            }
        }.runOnQueue(.main)

        OnDestroy {
            let reader = self.reader

            DispatchQueue.main.async {
                reader.stopSession()
            }
        }
    }

    private func createNdefMessage(
        _ input: NdefMessageInput
    ) throws -> NFCNDEFMessage {
        guard !input.records.isEmpty else {
            throw NfcError.invalidNdefMessage
        }

        let records = try input.records.map { record in
            guard let rawTnf = UInt8(exactly: record.tnf),
                let tnf = NFCTypeNameFormat(rawValue: rawTnf)
            else {
                throw NfcError.invalidNdefRecord
            }

            return NFCNDEFPayload(
                format: tnf,
                type: Data(record.type),
                identifier: Data(record.id),
                payload: Data(record.payload)
            )
        }

        return NFCNDEFMessage(records: records)
    }

    private func serializeNdefMessage(
        _ message: NFCNDEFMessage
    ) -> [String: Any] {
        return [
            "records": message.records.map { record in
                [
                    "tnf": Int(record.typeNameFormat.rawValue),
                    "type": Array(record.type).map { Int($0) },
                    "id": Array(record.identifier).map { Int($0) },
                    "payload": Array(record.payload).map { Int($0) },
                ] as [String: Any]
            }
        ]
    }
}
