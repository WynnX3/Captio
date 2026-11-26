/* SPDX-License-Identifier: AGPL-3.0-or-later */
/* Prevzaté z PlayCaption (webos/service/compat.js) skriptom tizen/sync.py. Neupravovať ručne. */
/* Kompatibilita se starším Node.js ve webOS 3.x (Node 0.12 a podobné). */
"use strict";

// Buffer.from existuje až od Node 4.5; ve 4.0-4.4 je to nepoužitelné Uint8Array.from.
exports.bufferFrom = function (text) {
    if (typeof Buffer.from === "function" && Buffer.from !== Uint8Array.from) return Buffer.from(text, "utf8");
    return new Buffer(text, "utf8");
};

// Starý Node zná jen send(buf, offset, length, port, address, cb); nový tento tvar také podporuje.
exports.send = function (socket, buffer, port, address, callback) {
    socket.send(buffer, 0, buffer.length, port, address, callback || function () {});
};

exports.finite = function (value) {
    return typeof value === "number" && isFinite(value);
};

exports.first = function (list, predicate) {
    for (var i = 0; i < list.length; i++) if (predicate(list[i])) return list[i];
    return undefined;
};
