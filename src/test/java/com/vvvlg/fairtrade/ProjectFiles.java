package com.vvvlg.fairtrade;

import java.nio.file.Path;

/**
 * Files of the project itself, for tests that read the sources, lang or data files. Every Minecraft version's
 * tests run in their own folder (versions/&lt;version&gt;/fabric); the build passes where the shared files are.
 */
public final class ProjectFiles {
	private static final Path ROOT = Path.of(System.getProperty("fairtrade.projectDir", "."));

	private ProjectFiles() {
	}

	/** A path relative to the project root, like "src/main/resources". */
	public static Path of(String relative) {
		return ROOT.resolve(relative);
	}
}
