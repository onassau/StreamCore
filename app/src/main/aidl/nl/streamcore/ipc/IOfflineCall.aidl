package nl.streamcore.ipc;

/** One call in either direction; the operations and their fields are in OfflineWire. */
interface IOfflineCall {
    Bundle call(int operation, in Bundle request);
}
