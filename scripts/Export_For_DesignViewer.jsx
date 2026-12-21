/**
 * Export_For_DesignViewer.jsx
 *
 * Promotes every Illustrator sublayer AND any named group directly inside a
 * parent layer to a top-level PDF-visible layer named "Parent / Sublayer",
 * preserving exact visual stacking order and visibility, and saves a
 * tablet-ready copy "<DocumentName>_DesignViewer.ai" alongside the original
 * file without modifying your original document.
 *
 * Usage in Adobe Illustrator:
 *   File -> Scripts -> Other Script... -> select Export_For_DesignViewer.jsx
 */
(function () {
    if (app.documents.length === 0) {
        alert("Please open an Illustrator document first.");
        return;
    }

    var doc = app.activeDocument;
    if (!doc.saved && !doc.fullName) {
        alert("Please save your document first so the exported copy can be saved next to it.");
        return;
    }

    var origFile = doc.fullName;
    var baseName = origFile.name.replace(/\.[^\.]+$/, "");
    var outFile = new File(origFile.parent.fsName + "/" + baseName + "_DesignViewer.ai");

    var leaves = [];
    var containersToRemove = [];

    function unlockItem(item) {
        try { item.locked = false; } catch (e) {}
        if (item.typename === "GroupItem") {
            for (var i = 0; i < item.pageItems.length; i++) {
                unlockItem(item.pageItems[i]);
            }
        }
    }

    function snapshotAndUnlock(layer, pathPrefix, parentVisible) {
        var fullPath = pathPrefix ? (pathPrefix + " / " + layer.name) : layer.name;
        var effVisible = parentVisible && layer.visible;
        layer.visible = true;
        layer.locked = false;

        if (layer.layers.length === 0) {
            leaves.push({
                layer: layer,
                fullName: fullPath,
                visible: effVisible
            });
            return;
        }

        var subs = [];
        for (var i = 0; i < layer.layers.length; i++) {
            subs.push(layer.layers[i]);
        }
        for (var j = 0; j < subs.length; j++) {
            snapshotAndUnlock(subs[j], fullPath, effVisible);
        }

        var directItems = [];
        for (var p = 0; p < layer.pageItems.length; p++) {
            directItems.push(layer.pageItems[p]);
        }

        var unnamedItems = [];
        for (var q = 0; q < directItems.length; q++) {
            var item = directItems[q];
            unlockItem(item);
            if (item.typename === "GroupItem" && item.name && item.name.length > 0) {
                var itemEffVisible = effVisible && !item.hidden;
                item.hidden = false;
                var grpLayer = doc.layers.add();
                grpLayer.name = fullPath + " / " + item.name;
                item.move(grpLayer, ElementPlacement.PLACEATBEGINNING);
                leaves.push({
                    layer: grpLayer,
                    fullName: fullPath + " / " + item.name,
                    visible: itemEffVisible
                });
            } else {
                unnamedItems.push(item);
            }
        }

        if (unnamedItems.length > 0) {
            var baseLayer = doc.layers.add();
            baseLayer.name = fullPath + " / (Base)";
            for (var u = unnamedItems.length - 1; u >= 0; u--) {
                unnamedItems[u].move(baseLayer, ElementPlacement.PLACEATBEGINNING);
            }
            leaves.push({
                layer: baseLayer,
                fullName: fullPath + " / (Base)",
                visible: effVisible
            });
        }

        containersToRemove.push(layer);
    }

    var topLayers = [];
    for (var t = 0; t < doc.layers.length; t++) {
        topLayers.push(doc.layers[t]);
    }
    for (var t2 = 0; t2 < topLayers.length; t2++) {
        snapshotAndUnlock(topLayers[t2], "", true);
    }

    for (var k = 0; k < leaves.length; k++) {
        var entry = leaves[k];
        entry.layer.locked = false;
        entry.layer.visible = true;
        entry.layer.move(doc, ElementPlacement.PLACEATEND);
        entry.layer.name = entry.fullName;
    }

    for (var c = 0; c < containersToRemove.length; c++) {
        var cont = containersToRemove[c];
        try {
            if (cont.layers.length === 0 && cont.pageItems.length === 0) {
                cont.locked = false;
                cont.visible = true;
                cont.remove();
            }
        } catch (e) {}
    }

    for (var r = 0; r < leaves.length; r++) {
        leaves[r].layer.visible = leaves[r].visible;
    }

    var saveOpts = new IllustratorSaveOptions();
    saveOpts.pdfCompatible = true;
    saveOpts.compressed = true;
    saveOpts.embedICCProfile = true;

    doc.saveAs(outFile, saveOpts);
    alert("Exported " + leaves.length + " layers/sublayers for DesignViewer:\n" + outFile.fsName);
})();
