package com.sahabul.agent;

import java.util.List;

/** Yapay zekânın bulduğu, testi olmayan bir kural. */
record Gap(String title, String requirement, String requirementQuote, String expected, String type, String topic,
		String className, String reason, List<String> sourceFiles, String exampleTest) {

	/** Testin yeri: her tür kendi klasörünün altındaki agent/ klasörüne yazılır. */
	String packageName() {
		return "com.sahabul." + type + ".agent." + topic;
	}

	String fullClassName() {
		return packageName() + "." + className;
	}

	String testPath() {
		return ProjectFiles.TESTS + "/" + type + "/agent/" + topic + "/" + className + ".java";
	}

}
