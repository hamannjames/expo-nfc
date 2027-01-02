[![Tests](https://github.com/hamannjames/expo-nfc/actions/workflows/test.yml/badge.svg?branch=main)](https://github.com/hamannjames/expo-nfc/actions/workflows/test.yml)

# A React Native (Expo) NFC package that just works!

NFC has come a long way for native Android and iOS. React Native has not kept up..... until now!

Welcome to the last NFC scanning package you will ever need. 

Note: NFC tag identifiers are intended for identification, not authentication. They should not be used as the sole mechanism for authorization, identity verification, or physical access control.

## Installation

```bash
npm install @jaspercreel87/expo-nfc
```

For non-Expo applications, you must also install the expo-modules package

```bash
npx install-expo-modules@latest
```

For Expo applications, in app.json, add the plugin:

```jsonc
{
    "expo": {
        "plugins": [
            [
                "@jaspercreel87/expo-nfc",
                {
                    "required": false, // optional, android, adds android.hardware.nfc as requirement for app to run
                    "nfcPermission" // optional, iOS, default permission string: Allow this app to scan NFC tags.
                }
            ]
        ]
    }
}
```

For bare React Native apps, add this to Android manifest:

```xml
<uses-permission android:name="android.permission.NFC"/>
```

Add this to Info.plist:

```xml
<key>NFCReaderUsageDescription</key>
<string>Allow this app to scan NFC tags.</string>
```

Add this to your entitlements list. <b>If you already have a readersession format array, add the TAG string. Do not replace</b>

```xml
<key>com.apple.developer.nfc.readersession.formats</key>
<array>
    <string>TAG</string>
</array>
```

## Usage

### Detect

```javascript
import ExpoNfc from '@jaspercreel87/expo-nfc'

export default function App() {
    useEffect(() => {
        ExpoNfc.startSession()

        const subscription = ExpoNfc.addListener('onTagDiscovered', (tag) => {
            console.log(tag) // demonstration
        })

        return () => {
            ExpoNfc.stopSession()
            subscription.remove()
        }
    })
}
```

It could not be simpler. Use it in a hook. Use it on screen focus. Use it anywhere and any way your heart desires. It even handles continuous polling on iOS.

### Read

Reading is capped to 1 tag per session. Only text records are handled at this time. Reading can only be done on Ndef supported tags.

```javascript
import ExpoNfc from '@jaspercreel87/expo-nfc'

export default function App() {
    const handleRead = async () => {
        const message = await ExpoNfc.readNdef()
        console.log(ExpoNfc.decodeTextRecord(message.records[0])) // message comes in bytes. Use the helper function to decode.
    }
}
```

### Write

Writing is also limited to one tag at a time. As of now, only text records are supported. Writing can only be done on Ndef supported tags.

```javascript
import ExpoNfc from '@jaspercreel87/expo-nfc'

export default function App() {
    const handleWrite = async () => {
        try {
            await ExpoNfc.writeNdef('Hello, NFC!')

            Alert.alert('Success', 'NFC tag written successfully')
        } catch (error) {
            Alert.alert('Error', 'Ah shucks.')
        }
    }
}
```

### Hook

The useNfcSession hook returns one value: isActive

```javascript
import { useNfcSession } from "@jaspercreel87/expo-nfc"

export default function App() {
    const {isActive} = useNfcSession();

    // ...
}
```

## Key Android/Ios distinctions/gotchas

- Android does not present a UI interface when scanning Nfc tags. Stopping the scanning session is up to the user. This can be handled in a cleanup function or a button in a custom interface.

- Android will present a system UI screen if a tag is scanned and no session has been started. To help your users know if an active session has been started, a hook has been provided. 

- Android will only allow reading another tag if the device is moved away from the previously read tag for 1 second. 

- iOS presents an interface. Starting sessions on iOs are best handled by a specific user interaction, like a button press.

- iOS does not distinguish between supported/enabled. Both methods are available to iOS for consistency, but they mean the same thing and will always have the same value.

## Methods on ExpoNfc:

- startSession(): Promise<void>;
- stopSession(): Promise<void>;
- isSupported(): boolean;
- isEnabled(): boolean;
- readNdef(): NdefMessage (see types)
- writeNdef(): Promise<void>

## Events on ExpoNfc:

- onTagDiscovered: (tag: NfcTag) => void;
- onSessionStarted: () => void;
- onSessionStopped: () => void;
- onSessionStateChanged: () => void;

## Properties in useNfcSession

- isActive: boolean

## TODO:

- NfcAdapter.ignore() failure handling
- Consistent cancellation error codes
- Reader-mode cleanup error propagation

## Upcoming Features:

- Custom instruction strings for iOS
- Skip Ndef check when scanning on Android