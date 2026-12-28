# A React Native (Expo) NFC package that just works!

NFC has come a long way for native Android and iOS. React Native has not kept up..... until now!

Welcome to the last NFC scanning package you will ever need. 

Note: NFC tag identifiers are intended for identification, not authentication. They should not be used as the sole mechanism for authorization, identity verification, or physical access control.

```javascript
import ExpoNfc from 'expo-nfc'

export default function App() {
    useEffect(() => {
        ExpoNfc.startSession()

        const subscription = ExpoNfc.addListener('onTagDiscovered', (tag) => {
            console.log(tag)
        })

        return () => {
            ExpoNfc.stopSession()
            subscription.remove()
        }
    })
}
```

It could not be simpler. Use it in a hook. Use it on screen focus. Use it anywhere and any way your heart desires. It even handles continuous polling on iOS.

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