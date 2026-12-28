# A React Native (Expo) NFC package that just works!

NFC has come a long way for native Android and iOS. React Native has not kept up..... until now!

Welcome to the last NFC scanning package you will ever need. 

```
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