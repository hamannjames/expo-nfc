/// <reference types="jest" />

import { renderHook, act } from '@testing-library/react-native';
import ExpoNfcModule from '../ExpoNfcModule';
import { useNfcSession } from '../hooks/useNfcSession';

jest.mock('../ExpoNfcModule', () => ({
    __esModule: true,
    default: {
        isSessionActive: jest.fn(),
        addListener: jest.fn(),
    },
}));

const nativeModule = jest.mocked(ExpoNfcModule);

let sessionActive: boolean;
let listeners: Set<() => void>;

function emitSessionStateChanged(active: boolean) {
    sessionActive = active;

    listeners.forEach(listener => listener());
}

beforeEach(() => {
    jest.resetAllMocks();

    sessionActive = false;
    listeners = new Set();

    nativeModule.isSessionActive.mockImplementation(
        () => sessionActive
    );

    nativeModule.addListener.mockImplementation(
        (_eventName, listener) => {
            const callback = listener as () => void;

            listeners.add(callback);

            return {
                remove: jest.fn(() => {
                    listeners.delete(callback);
                }),
            };
        }
    );
});

describe('useNfcSession - initial state', () => {
    it('returns false when no session is active', async () => {
        const { result } = await renderHook(() => useNfcSession());

        expect(result.current.isActive).toBe(false);
    });

    it('returns true when a session is already active', async () => {
        sessionActive = true;

        const { result } = await renderHook(() => useNfcSession());

        expect(result.current.isActive).toBe(true);
    });
});

describe('useNfcSession - state transitions', () => {
    it('updates when a session becomes active', async () => {
        const { result } = await renderHook(() => useNfcSession());

        expect(result.current.isActive).toBe(false);

        await act(() => {
            emitSessionStateChanged(true);
        });

        expect(result.current.isActive).toBe(true);
    });

    it('updates when a session becomes inactive', async () => {
        sessionActive = true;

        const { result } = await renderHook(() => useNfcSession());

        expect(result.current.isActive).toBe(true);

        await act(() => {
            emitSessionStateChanged(false);
        });

        expect(result.current.isActive).toBe(false);
    });

    it('handles repeated session state changes', async () => {
        const { result } = await renderHook(() => useNfcSession());

        for (const active of [true, false, true, false]) {
            await act(() => {
                emitSessionStateChanged(active);
            });

            expect(result.current.isActive).toBe(active);
        }
    });

    it('handles events without a state change', async () => {
        const { result } = await renderHook(() => useNfcSession());

        await act(() => {
            emitSessionStateChanged(false);
        });

        expect(result.current.isActive).toBe(false);
    });
});

describe('useNfcSession - state transitions', () => {
    it('updates when a session becomes active', async () => {
        const { result } = await renderHook(() => useNfcSession());

        expect(result.current.isActive).toBe(false);

        await act(() => {
            emitSessionStateChanged(true);
        });

        expect(result.current.isActive).toBe(true);
    });

    it('updates when a session becomes inactive', async () => {
        sessionActive = true;

        const { result } = await renderHook(() => useNfcSession());

        expect(result.current.isActive).toBe(true);

        await act(() => {
            emitSessionStateChanged(false);
        });

        expect(result.current.isActive).toBe(false);
    });

    it('handles repeated session state changes', async () => {
        const { result } = await renderHook(() => useNfcSession());

        for (const active of [true, false, true, false]) {
            await act(() => {
                emitSessionStateChanged(active);
            });

            expect(result.current.isActive).toBe(active);
        }
    });

    it('handles events without a state change', async () => {
        const { result } = await renderHook(() => useNfcSession());

        await act(() => {
            emitSessionStateChanged(false);
        });

        expect(result.current.isActive).toBe(false);
    });
});

describe('useNfcSession - subscriptions', () => {
    it('subscribes to session state changes', async () => {
        await renderHook(() => useNfcSession());

        expect(nativeModule.addListener).toHaveBeenCalledWith(
            'onSessionStateChanged',
            expect.any(Function)
        );

        expect(listeners.size).toBe(1);
    });

    it('removes its subscription on unmount', async () => {
        const { unmount } = await renderHook(() => useNfcSession());

        expect(listeners.size).toBe(1);

        await unmount();

        expect(listeners.size).toBe(0);
    });

    it('does not recreate subscriptions on rerender', async () => {
        const { rerender } = await renderHook(() => useNfcSession());

        const subscriptionCount =
            nativeModule.addListener.mock.calls.length;

        await rerender(undefined);
        await rerender(undefined);

        expect(nativeModule.addListener).toHaveBeenCalledTimes(
            subscriptionCount
        );

        expect(listeners.size).toBe(1);
    });

    it('does not recreate subscriptions on state changes', async () => {
        await renderHook(() => useNfcSession());

        const subscriptionCount =
            nativeModule.addListener.mock.calls.length;

        await act(() => {
            emitSessionStateChanged(true);
        });

        expect(nativeModule.addListener).toHaveBeenCalledTimes(
            subscriptionCount
        );
    });
});

describe('useNfcSession - multiple consumers', () => {
    it('synchronizes state across multiple consumers', async () => {
        const first = await renderHook(() => useNfcSession());
        const second = await renderHook(() => useNfcSession());

        expect(listeners.size).toBe(2);

        await act(() => {
            emitSessionStateChanged(true);
        });

        expect(first.result.current.isActive).toBe(true);
        expect(second.result.current.isActive).toBe(true);

        await act(() => {
            emitSessionStateChanged(false);
        });

        expect(first.result.current.isActive).toBe(false);
        expect(second.result.current.isActive).toBe(false);
    });

    it('removes only the unmounted consumer subscription', async () => {
        const first = await renderHook(() => useNfcSession());
        const second = await renderHook(() => useNfcSession());

        await first.unmount();

        expect(listeners.size).toBe(1);

        await act(() => {
            emitSessionStateChanged(true);
        });

        expect(second.result.current.isActive).toBe(true);
    });

    it('removes all subscriptions when consumers unmount', async () => {
        const first = await renderHook(() => useNfcSession());
        const second = await renderHook(() => useNfcSession());

        await first.unmount();
        await second.unmount();

        expect(listeners.size).toBe(0);
    });
});