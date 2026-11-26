/* SPDX-License-Identifier: AGPL-3.0-or-later */
"use strict";
var Service = require("webos-service");
var dgram = require("dgram");
var os = require("os");
var crypto = require("crypto");
var parse = require("./protocol").parse;
var compat = require("./compat");
var service = new Service(require("./package.json").name);
require("./switch-input").register(service);
var subscriptions = {};
var socket = null;
var announceTimer = null;
var ready = false;
var storyPeer = null;
var receiverName = "LG PlayCaption";
var localAddresses = [];
var networkReady = false;
var announcement = null;
var sender = null;
var senderSeen = 0;
var rejectedAt = 0;

function notify(payload) {
    Object.keys(subscriptions).forEach(function (key) { subscriptions[key].respond(payload); });
}

function stop() {
    clearInterval(announceTimer);
    announceTimer = null;
    ready = false;
    networkReady = false;
    announcement = null;
    storyPeer = null;
    sender = null;
    senderSeen = 0;
    rejectedAt = 0;
    if (socket) { try { socket.close(); } catch (error) {} }
    socket = null;
}

function start() {
    if (socket) return;
    var receiver = dgram.createSocket("udp4");
    socket = receiver;
    function announce() {
        if (socket !== receiver) return;
        try {
            // Po obnovení Wi-Fi/LAN se IP i broadcast mohou změnit bez restartu služby.
            var addresses = [];
            var ips = [];
            var identity = os.hostname();
            var interfaces = os.networkInterfaces();
            Object.keys(interfaces).forEach(function (name) {
                interfaces[name].forEach(function (iface) {
                    if (iface.internal || iface.family !== "IPv4") return;
                    identity += iface.mac;
                    ips.push(iface.address);
                    var ip = iface.address.split(".");
                    var mask = (iface.netmask || "255.255.255.0").split(".");
                    addresses.push(ip.map(function (part, i) { return Number(part) | (255 ^ Number(mask[i])); }).join("."));
                });
            });
            var id = crypto.createHash("sha256").update(identity).digest("hex").slice(0, 12);
            var name = "LG PlayCaption · " + id.toUpperCase();
            var changed = receiverName !== name || networkReady !== (addresses.length > 0) || localAddresses.join() !== ips.join();
            receiverName = name;
            networkReady = addresses.length > 0;
            localAddresses = ips;
            announcement = compat.bufferFrom("PLAYCAPTION_TV\tlg-" + id + "\t" + receiverName + "\t0");
            if (changed) notify({ returnValue:true, ready:ready, networkReady:networkReady, name:receiverName, addresses:localAddresses });
            addresses.forEach(function (address) {
                compat.send(receiver, announcement, 41988, address, function (error) {
                    if (error) console.error("PlayCaption discovery:", error.code || error);
                });
            });
        } catch (error) {
            console.error("PlayCaption announce:", error && error.message);
            notify({ returnValue: true, diagnostic: "announce: " + (error && error.message) });
        }
    }
    receiver.on("error", function (error) {
        if (socket !== receiver) return;
        console.error("PlayCaption UDP:", error.code || error);
        notify({ returnValue: false, errorText: "Příjem UDP selhal: " + (error.code || error.message) });
        stop();
    });
    receiver.on("message", function (buffer, remote) {
        if (socket !== receiver) return;
        var query = buffer.length === 49 && /^PLAYCAPTION_FIND\t([a-f0-9]{32})$/.exec(buffer.toString("utf8"));
        if (query && ready && announcement) {
            compat.send(receiver, Buffer.concat([announcement, compat.bufferFrom("\t" + query[1])]), remote.port, remote.address);
            return;
        }
        var packet = parse(buffer);
        var now = Date.now();
        if (!packet) return;
        // Starý Android mění UDP porty: do budoucího párování držíme zdroj podle IP.
        if (sender && sender !== remote.address && now - senderSeen < 5000) {
            if (!rejectedAt || now - rejectedAt >= 5000) {
                rejectedAt = now;
                notify({ returnValue: true, otherSender: true });
            }
            return;
        }
        if (packet.kind === "storyQuery") {
            compat.send(receiver, compat.bufferFrom("PCA1\t" + packet.id + "\tready"), remote.port, remote.address);
            return;
        }
        if (sender !== remote.address) storyPeer = null;
        sender = remote.address;
        senderSeen = now;
        if (packet.kind === "story") storyPeer = {id:packet.id,address:remote.address,port:remote.port};
        notify({ returnValue: true, packet: packet, source: remote.address });
    });
    receiver.bind(41989, "0.0.0.0", function () {
        if (socket !== receiver) return;
        try {
            receiver.setBroadcast(true);
            ready = true;
            announce();
            notify({ returnValue: true, ready: true, networkReady: networkReady, name: receiverName, addresses: localAddresses });
            announceTimer = setInterval(announce, 2000);
        } catch (error) {
            console.error("PlayCaption bind:", error && error.message);
            notify({ returnValue: false, errorText: "Spuštění příjmu selhalo: " + (error && error.message) });
            stop();
        }
    });
}

service.register("listen", function (message) {
    if (!message.isSubscription) {
        message.respond({ returnValue: false, errorText: "Vyžadováno subscribe: true." });
        return;
    }
    subscriptions[message.uniqueToken] = message;
    message.respond({ returnValue: true, ready: ready, networkReady: networkReady, name: receiverName, addresses: localAddresses });
    try { start(); }
    catch (error) {
        console.error("PlayCaption start:", error && error.message);
        message.respond({ returnValue: false, errorText: "Start příjmu selhal: " + (error && error.message) });
    }
}, function (message) {
    delete subscriptions[message.uniqueToken];
    if (Object.keys(subscriptions).length === 0) stop();
});

service.register("storyAck", function (message) {
    var p = message.payload || {};
    if (!socket || !storyPeer || p.id !== storyPeer.id || ["reading", "done"].indexOf(p.state) < 0) {
        message.respond({returnValue:false}); return;
    }
    compat.send(socket, compat.bufferFrom("PCA1\t" + p.id + "\t" + p.state), storyPeer.port, storyPeer.address, function (error) {
        message.respond({returnValue:!error});
    });
});
