// Define your exported module types here.
export type NfcTag = {
    id: string;
    technologies: string[];
};

export type NdefRecord = {
    tnf: number;
    type: number[];
    id?: number[];
    payload: number[];
};

export type NdefMessage = {
    records: NdefRecord[];
};

export type NdefWriteInput = string | NdefMessage;

export type ExpoNfcModuleEvents = {
    onTagDiscovered: (tag: NfcTag) => void;
    onSessionStarted: () => void;
    onSessionStopped: () => void;
    onSessionStateChanged: () => void;
};

export enum NdefTnf {
    Empty = 0,
    WellKnown = 1,
    MimeMedia = 2,
    AbsoluteUri = 3,
    External = 4,
    Unknown = 5,
    Unchanged = 6,
    Reserved = 7
}

export interface NfcSubscription {
    remove(): void;
}

export interface ExpoNfcModuleInterface {
    isSupported(): boolean;
    isEnabled(): boolean;
    isSessionActive(): boolean;
    startSession(): Promise<void>;
    stopSession(): Promise<void>;
    writeNdef(input: NdefWriteInput): Promise<void>;
    readNdef(): Promise<NdefMessage>;
}

export interface ExpoNfcApi extends ExpoNfcModuleInterface {
    createTextRecord(text: string, language?: string): NdefRecord;
    decodeTextRecord(record: NdefRecord): string;

    addListener(
        eventName: keyof ExpoNfcModuleEvents,
        listener: ExpoNfcModuleEvents[keyof ExpoNfcModuleEvents]
    ): NfcSubscription;
}