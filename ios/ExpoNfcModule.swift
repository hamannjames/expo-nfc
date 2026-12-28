import ExpoModulesCore

public class ExpoNfcModule: Module {
  private let reader = NfcReaderManager()

  public func definition() -> ModuleDefinition {
      Name("ExpoNfc")

      Events(
        "onTagDiscovered",
        "onSessionStarted",
        "onSessionStopped"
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

          self.reader.onSessionInvalidated = { [weak self] error in
              self?.sendEvent("onSessionStopped", [
                  "message": error.localizedDescription,
                  "code": (error as NSError).code
              ])
          }
      }

      Function("isSupported") {
          self.reader.isSupported
      }

      Function("isEnabled") {
          self.reader.isEnabled
      }

      AsyncFunction("isSessionActive") {
          self.reader.isSessionActive
      }.runOnQueue(.main)

      AsyncFunction("startSession") {
          try self.reader.startSession()
      }.runOnQueue(.main)

      AsyncFunction("stopSession") {
          self.reader.stopSession()
      }.runOnQueue(.main)

      OnDestroy {
          let reader = self.reader

          DispatchQueue.main.async {
              reader.stopSession()
          }
      }
  }
}