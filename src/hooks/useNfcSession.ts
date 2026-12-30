import { useSyncExternalStore } from "react";
import ExpoNfcModule from "../ExpoNfcModule";

function subscribe(onStoreChange: () => void) {
    const subscription = ExpoNfcModule.addListener(
        "onSessionStateChanged",
        onStoreChange
    );

    return () => subscription.remove();
}

function getSnapshot() {
    return ExpoNfcModule.isSessionActive();
}

export function useNfcSession() {
    const isActive = useSyncExternalStore(
        subscribe,
        getSnapshot
    );

    return { isActive };
}