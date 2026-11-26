/* SPDX-License-Identifier: AGPL-3.0-or-later */
/* Kompatibilita se starým prohlížečem ve webOS 3.x (Chromium 38): chybějící funkce ES2015+
   a viditelné hlášení chyb přímo na TV, aby šlo poznat, co se nespustilo. */
(function () {
    "use strict";

    if (!Array.from) {
        Array.from = function (source, mapFn) {
            var result = [], i;
            if (typeof source === "string") {
                for (i = 0; i < source.length; i++) {
                    var code = source.charCodeAt(i), next = source.charCodeAt(i + 1);
                    if (code >= 0xD800 && code <= 0xDBFF && next >= 0xDC00 && next <= 0xDFFF) {
                        result.push(source.charAt(i) + source.charAt(i + 1)); i++;
                    } else result.push(source.charAt(i));
                }
            } else {
                for (i = 0; source && i < source.length; i++) result.push(source[i]);
            }
            return mapFn ? result.map(mapFn) : result;
        };
    }
    function define(target, name, fn) {
        if (!target[name]) Object.defineProperty(target, name, { value: fn, writable: true, configurable: true });
    }
    define(Array.prototype, "find", function (predicate, thisArg) {
        for (var i = 0; i < this.length; i++) if (predicate.call(thisArg, this[i], i, this)) return this[i];
        return undefined;
    });
    define(Array.prototype, "findIndex", function (predicate, thisArg) {
        for (var i = 0; i < this.length; i++) if (predicate.call(thisArg, this[i], i, this)) return i;
        return -1;
    });
    define(String.prototype, "trimEnd", function () { return this.replace(/\s+$/, ""); });
    define(String.prototype, "trimStart", function () { return this.replace(/^\s+/, ""); });
    if (!Number.isFinite) Number.isFinite = function (value) { return typeof value === "number" && isFinite(value); };

    // Poslední chyba skriptu se zobrazí v rohu obrazovky (jinak by na TV nebyla vidět nikde).
    function report(text) {
        try {
            var node = document.getElementById("diag");
            if (!node) return;
            node.textContent = "Chyba skriptu: " + String(text).slice(0, 300);
            node.hidden = false;
        } catch (error) {}
    }
    window.PlayCaptionReport = report;
    window.addEventListener("error", function (event) {
        report((event.message || "neznámá chyba") + (event.filename ? " · " + String(event.filename).split("/").pop() + ":" + event.lineno : ""));
    });
}());
