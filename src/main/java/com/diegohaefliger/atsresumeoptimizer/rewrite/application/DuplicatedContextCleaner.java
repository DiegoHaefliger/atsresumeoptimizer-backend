package com.diegohaefliger.atsresumeoptimizer.rewrite.application;

import com.diegohaefliger.atsresumeoptimizer.NormalizedText;
import com.diegohaefliger.atsresumeoptimizer.ai.ResumeEntry;
import com.diegohaefliger.atsresumeoptimizer.ai.StructuredResume;
import com.diegohaefliger.atsresumeoptimizer.ai.TextSpan;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Modelo pequeno copia um bullet no contexto, às vezes com a lista de tecnologias no fim; o PDF sai com a frase duas vezes. */
final class DuplicatedContextCleaner {

	private static final double SAME_TEXT_RATIO = 0.8;
	private static final int MIN_WORD_LENGTH = 3;
	private static final Pattern WORD_SEPARATOR = Pattern.compile("[^\\p{Alnum}]+");
	private static final String LINE_BREAK = "\n";

	private DuplicatedContextCleaner() {
	}

	static StructuredResume apply(StructuredResume content) {
		return content.withSections(content.sections().stream()
				.map(section -> section.withEntries(section.entries().stream().map(DuplicatedContextCleaner::cleaned).toList()))
				.toList());
	}

	private static ResumeEntry cleaned(ResumeEntry entry) {
		if (entry.context() == null || entry.context().isBlank()) {
			return entry;
		}
		Set<String> technologyWords = words(entry.technologies());
		List<Set<String>> bulletWords = entry.bullets().stream().map(bullet -> words(TextSpan.plainText(bullet))).toList();
		String kept = Arrays.stream(entry.context().split(LINE_BREAK))
				.filter(line -> bulletWords.stream().noneMatch(bullet -> repeats(line, bullet, technologyWords)))
				.collect(Collectors.joining(LINE_BREAK))
				.strip();
		String context = kept.isEmpty() ? null : kept;
		return context != null && context.equals(entry.context()) ? entry
				: new ResumeEntry(entry.heading(), entry.period(), entry.subheading(), context, entry.bullets(),
						entry.technologies(), entry.results());
	}

	private static boolean repeats(String contextLine, Set<String> bulletWords, Set<String> technologyWords) {
		Set<String> line = words(contextLine);
		line.removeAll(technologyWords);
		Set<String> bullet = new HashSet<>(bulletWords);
		bullet.removeAll(technologyWords);
		if (line.isEmpty() || bullet.isEmpty()) {
			return false;
		}
		Set<String> shared = new HashSet<>(line);
		shared.retainAll(bullet);
		return (double) shared.size() / line.size() >= SAME_TEXT_RATIO
				&& (double) shared.size() / bullet.size() >= SAME_TEXT_RATIO;
	}

	private static Set<String> words(String text) {
		return Arrays.stream(WORD_SEPARATOR.split(NormalizedText.of(text)))
				.filter(word -> word.length() >= MIN_WORD_LENGTH)
				.collect(Collectors.toCollection(HashSet::new));
	}
}
