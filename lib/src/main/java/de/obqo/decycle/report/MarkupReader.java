package de.obqo.decycle.report;

import static de.obqo.decycle.report.ResourcesExtractor.getResourceAsString;
import static j2html.TagCreator.rawHtml;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Scanner;

import j2html.tags.DomContent;

class MarkupReader {

    static DomContent rawHtmlWithInlineFile(final String path) {
        final String contentAsString = getResourceAsString(path);
        return rawHtml(contentAsString);
    }

    static DomContent rawHtmlWithInlineFile_min(final String path) {
        final String contentAsString = getResourceAsString(path);
        return rawHtml(minifyMarkup(contentAsString));
    }

    static String base64FromFile_min(final String path) {
        final String contentAsString = getResourceAsString(path);
        return Base64.getEncoder().encodeToString(minifyMarkup(contentAsString).getBytes(StandardCharsets.UTF_8));
    }

    private static String minifyMarkup(final String input) {
        // very basic markup minifier: trim all lines and remove empty lines
        final Scanner scanner = new Scanner(input);
        final StringBuilder builder = new StringBuilder();

        String line;
        while (scanner.hasNext()) {
            line = scanner.nextLine().trim();
            if (line.isEmpty()) {
                continue;
            }
            if (line.charAt(0) != '<') { // line break within tag or attribute
                builder.append(' ');
            }
            builder.append(line);
        }
        return builder.toString();
    }
}
