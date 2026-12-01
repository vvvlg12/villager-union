package com.vvvlg.fairtrade.network;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * Every payload the server sends has a handler on the client, in the shared client and in the 1.21.1 one, which is
 * written by hand (the 1.21.1 elder's slate once did nothing for want of one). Read from the sources.
 */
class ClientHandlersTest {
	private static final String CLIENT = "client/java/com/vvvlg/fairtrade/client/FairTradeClient.java";

	@Test
	void everyPayloadTheServerSendsIsHandledOnEveryClient() throws IOException {
		Path root = root();
		assumeTrue(root != null, "not run from a checkout");
		String network = Files.readString(root.resolve("src/main/java/com/vvvlg/fairtrade/network/FairTradeNetwork.java"));
		List<String> payloads = new ArrayList<>();
		Matcher found = Pattern.compile("new ToClient<>\\((\\w+)\\.TYPE").matcher(network);
		while (found.find()) {
			payloads.add(found.group(1));
		}

		assertTrue(payloads.size() > 10, "found no payloads: " + payloads);
		for (Path client : List.of(root.resolve("src").resolve(CLIENT), root.resolve("versions/1.21.1/src").resolve(CLIENT))) {
			String source = Files.readString(client);
			for (String payload : payloads) {
				assertTrue(source.contains(payload + ".TYPE"), client + " has no handler for " + payload);
			}
		}
	}

	private static Path root() {
		for (Path path = Path.of("").toAbsolutePath(); path != null; path = path.getParent()) {
			if (Files.exists(path.resolve("src/main/java/com/vvvlg/fairtrade/network/FairTradeNetwork.java"))
				&& Files.exists(path.resolve("versions/1.21.1/src/" + CLIENT))) {
				return path;
			}
		}

		return null;
	}
}
