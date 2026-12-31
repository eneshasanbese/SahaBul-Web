package com.sahabul.agent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/** JaCoCo ölçümü: testlerin çalıştırdığı satır sayısı ve hiç çalışmayan satırlar. */
record Coverage(int coveredLines, int allLines, List<String> uncovered) {

	static final Coverage NONE = new Coverage(0, 0, List.of());

	/** JaCoCo'nun jacoco.xml raporunu okur. */
	static Coverage read(Document report) {
		int covered = 0;
		int all = 0;
		List<String> uncovered = new ArrayList<>();
		NodeList files = report.getElementsByTagName("sourcefile");
		for (int i = 0; i < files.getLength(); i++) {
			Element file = (Element) files.item(i);
			List<String> missed = new ArrayList<>();
			NodeList lines = file.getElementsByTagName("line");
			for (int j = 0; j < lines.getLength(); j++) {
				Element line = (Element) lines.item(j);
				all++;
				// ci: satırda çalışan komut sayısı
				if (line.getAttribute("ci").equals("0")) {
					missed.add(line.getAttribute("nr"));
				} else {
					covered++;
				}
			}
			if (!missed.isEmpty()) {
				String folder = ((Element) file.getParentNode()).getAttribute("name");
				uncovered.add(folder + "/" + file.getAttribute("name") + ": satır " + String.join(", ", missed));
			}
		}
		return new Coverage(covered, all, uncovered);
	}

	boolean measured() {
		return coveredLines > 0;
	}

	String percent() {
		return measured() ? String.format(Locale.forLanguageTag("tr"), "%%%.1f (%d / %d satır)",
				100.0 * coveredLines / allLines, coveredLines, allLines) : "ölçülmedi";
	}

	String list() {
		return measured() ? String.join("\n", uncovered) : "Ölçüm yok.";
	}

}
