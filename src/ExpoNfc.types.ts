// Define your exported module types here.
export type NfcTag = {
    id: string;
    technologies: string[];
};

export type ExpoNfcModuleEvents = {
    onTagDiscovered: (tag: NfcTag) => void;
    onSessionStarted: () => void;
    onSessionStopped: () => void;
};