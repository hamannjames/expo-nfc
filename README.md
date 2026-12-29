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

```json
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

For bare React Native apps, add this to Android manifest

```xml
<uses-permission android:name="android.permission.NFC"/>
```

and this to iOS

```plist
<key>NFCReaderUsageDescription</key>
<string>Allow this app to scan NFC tags.</string>
```

## Usage

### Reading

```javascript
import ExpoNfc from 'expo-nfc'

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

### Writing

iOS only. In branch now, documentation incoming

## Methods:

- startSession(): Promise<void>;
- stopSession(): Promise<void>;
- isSupported(): boolean;
- isEnabled(): boolean;

## Events:

- onTagDiscovered: (tag: NfcTag) => void;
- onSessionStarted: () => void;
- onSessionStopped: () => void;

## Upcoming Features:

- Better error handling in android reader callback
- Merge existing iOS entitlements in plugin