package com.diegohaefliger.atsresumeoptimizer.rewrite.application;

import com.diegohaefliger.atsresumeoptimizer.NormalizedText;
import com.diegohaefliger.atsresumeoptimizer.ai.ResumeEntry;
import com.diegohaefliger.atsresumeoptimizer.ai.ResumeSection;
import com.diegohaefliger.atsresumeoptimizer.ai.ResumeSectionKind;
import com.diegohaefliger.atsresumeoptimizer.ai.ResumeSectionSemanticType;
import com.diegohaefliger.atsresumeoptimizer.ai.StructuredResume;
import com.diegohaefliger.atsresumeoptimizer.ai.TextSpan;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.StringUtils;

/** DE→PARA: cargo, período, empresa e formação são fatos do original; da IA só fica o texto reescrito de cada entrada. */
final class EntryFactReconciler {

	private static final Logger LOGGER = LoggerFactory.getLogger(EntryFactReconciler.class);
	private static final Set<ResumeSectionSemanticType> REWRITTEN_ENTRY_TYPES =
			Set.of(ResumeSectionSemanticType.EXPERIENCE, ResumeSectionSemanticType.PROJECTS);
	private static final Pattern WORD_SEPARATOR = Pattern.compile("[^\\p{Alnum}]+");
	private static final int MIN_WORD_LENGTH = 2;

	private final List<ResumeEntry> originalRewritable;
	private final List<ResumeEntry> originalEducation;
	private final boolean originalIsStructured;

	private EntryFactReconciler(StructuredResume original, boolean originalIsStructured) {
		this.originalRewritable = entriesOf(original, REWRITTEN_ENTRY_TYPES);
		this.originalEducation = entriesOf(original, Set.of(ResumeSectionSemanticType.EDUCATION));
		this.originalIsStructured = originalIsStructured;
	}

	static EntryFactReconciler fromEditor(StructuredResume original) {
		return new EntryFactReconciler(original, true);
	}

	static EntryFactReconciler fromParsedText(StructuredResume original) {
		return new EntryFactReconciler(original, false);
	}

	StructuredResume apply(StructuredResume adapted) {
		Map<ResumeEntry, ResumeEntry> matches = match(entriesOf(adapted, REWRITTEN_ENTRY_TYPES));
		List<ResumeSection> sections = new ArrayList<>();
		boolean educationPlaced = false;
		for (ResumeSection section : adapted.sections()) {
			if (section.semanticType() == ResumeSectionSemanticType.EDUCATION && !originalEducation.isEmpty()) {
				if (!educationPlaced) {
					sections.add(withOriginalEducation(section));
					educationPlaced = true;
				}
			} else if (REWRITTEN_ENTRY_TYPES.contains(section.semanticType())) {
				sections.add(section.withEntries(section.entries().stream()
						.map(entry -> matches.containsKey(entry) ? reconciled(entry, matches.get(entry)) : entry)
						.toList()));
			} else {
				sections.add(section);
			}
		}
		return adapted.withSections(sections);
	}

	private ResumeSection withOriginalEducation(ResumeSection adapted) {
		if (!adapted.entries().equals(originalEducation)) {
			LOGGER.warn("Reescrita DE→PARA: formação voltou ao original, a IA tinha alterado {} entrada(s)",
					adapted.entries().size());
		}
		return new ResumeSection(adapted.title(), ResumeSectionSemanticType.EDUCATION, ResumeSectionKind.ENTRIES, null,
				List.of(), List.of(), originalEducation);
	}

	private Map<ResumeEntry, ResumeEntry> match(List<ResumeEntry> adaptedEntries) {
		List<Set<String>> adaptedWords = adaptedEntries.stream().map(EntryFactReconciler::allWords).toList();
		List<Set<String>> originalWords = originalRewritable.stream().map(EntryFactReconciler::allWords).toList();
		List<int[]> candidates = new ArrayList<>();
		for (int adapted = 0; adapted < adaptedEntries.size(); adapted++) {
			for (int original = 0; original < originalRewritable.size(); original++) {
				if (similarity(adaptedWords.get(adapted), originalWords.get(original)) > 0) {
					candidates.add(new int[] {adapted, original});
				}
			}
		}
		candidates.sort((left, right) -> Double.compare(
				similarity(adaptedWords.get(right[0]), originalWords.get(right[1])),
				similarity(adaptedWords.get(left[0]), originalWords.get(left[1]))));
		Map<ResumeEntry, ResumeEntry> matches = new IdentityHashMap<>();
		Set<Integer> usedOriginals = new HashSet<>();
		for (int[] candidate : candidates) {
			ResumeEntry adapted = adaptedEntries.get(candidate[0]);
			if (!matches.containsKey(adapted) && usedOriginals.add(candidate[1])) {
				matches.put(adapted, originalRewritable.get(candidate[1]));
			}
		}
		return matches;
	}

	private ResumeEntry reconciled(ResumeEntry adapted, ResumeEntry original) {
		String period = StringUtils.hasText(original.period()) || originalIsStructured ? original.period() : adapted.period();
		boolean restoreTitles = originalIsStructured || hasBothTitles(original) || addsWords(adapted, original);
		String heading = restoreTitles ? original.heading() : adapted.heading();
		String subheading = restoreTitles ? original.subheading() : adapted.subheading();
		logChange("cargo/título", adapted.heading(), heading);
		logChange("período", adapted.period(), period);
		logChange("empresa/local", adapted.subheading(), subheading);
		return new ResumeEntry(heading, period, subheading, adapted.context(), adapted.bullets(), adapted.technologies(),
				adapted.results());
	}

	private static boolean hasBothTitles(ResumeEntry entry) {
		return StringUtils.hasText(entry.heading()) && StringUtils.hasText(entry.subheading());
	}

	private static boolean addsWords(ResumeEntry adapted, ResumeEntry original) {
		Set<String> introduced = words(adapted.heading(), adapted.subheading());
		introduced.removeAll(words(original.heading(), original.subheading()));
		return !introduced.isEmpty();
	}

	private static void logChange(String field, String from, String to) {
		if (!Objects.equals(blankToNull(from), blankToNull(to))) {
			LOGGER.warn("Reescrita DE→PARA: {} \"{}\" → \"{}\"", field, from, to);
		}
	}

	private static String blankToNull(String text) {
		return StringUtils.hasText(text) ? text.strip() : null;
	}

	private static List<ResumeEntry> entriesOf(StructuredResume content, Set<ResumeSectionSemanticType> types) {
		return content.sections().stream()
				.filter(section -> types.contains(section.semanticType()))
				.flatMap(section -> section.entries().stream())
				.toList();
	}

	private static Set<String> allWords(ResumeEntry entry) {
		Stream<String> bulletTexts = Stream.concat(entry.bullets().stream(), entry.results().stream()).map(TextSpan::plainText);
		Stream<String> fields = Stream.of(entry.heading(), entry.period(), entry.subheading(), entry.context(),
				entry.technologies());
		return words(Stream.concat(fields, bulletTexts).toArray(String[]::new));
	}

	private static Set<String> words(String... texts) {
		return Arrays.stream(texts)
				.flatMap(text -> Arrays.stream(WORD_SEPARATOR.split(NormalizedText.of(text))))
				.filter(word -> word.length() >= MIN_WORD_LENGTH)
				.collect(Collectors.toCollection(HashSet::new));
	}

	private static double similarity(Set<String> left, Set<String> right) {
		if (left.isEmpty() || right.isEmpty()) {
			return 0;
		}
		Set<String> intersection = new HashSet<>(left);
		intersection.retainAll(right);
		Set<String> union = new HashSet<>(left);
		union.addAll(right);
		return (double) intersection.size() / union.size();
	}
}
