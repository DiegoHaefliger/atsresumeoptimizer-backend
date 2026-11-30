package com.diegohaefliger.atsresumeoptimizer.rewrite.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.diegohaefliger.atsresumeoptimizer.ai.ResumeEntry;
import com.diegohaefliger.atsresumeoptimizer.ai.ResumeSection;
import com.diegohaefliger.atsresumeoptimizer.ai.ResumeSectionKind;
import com.diegohaefliger.atsresumeoptimizer.ai.ResumeSectionSemanticType;
import com.diegohaefliger.atsresumeoptimizer.ai.StructuredResume;
import com.diegohaefliger.atsresumeoptimizer.ai.TextSpan;
import java.util.List;
import org.junit.jupiter.api.Test;

class EntryFactReconcilerTest {

	private static final ResumeEntry ORIGINAL_CWI = new ResumeEntry("Analista Desenvolvedor", "08/2009 - 10/2014",
			"CWI Software | Porto Alegre", null, bullets("Desenvolvimento de sistemas web e desktop para captura de crédito"),
			null);
	private static final ResumeEntry ORIGINAL_ACME = new ResumeEntry("Desenvolvedor Java", "11/2014 - 03/2020",
			"Acme | Curitiba", null, bullets("Manutenção de APIs REST em Java"), null);
	private static final ResumeEntry ORIGINAL_FACENSA = new ResumeEntry("", "01/2002 - 11/2012", "CNEC / Facensa",
			"Aluno destaque (TCC)", bullets("Bacharelado - Sistemas de Informação"), null);

	@Test
	void putsBackRoleCompanyAndLocationTheAiShuffledBetweenFields() {
		ResumeEntry shuffled = new ResumeEntry("Analista Desenvolvedor | Porto Alegre", "08/2009 - 10/2014", "CWI SOFTWARE",
				null, bullets("Desenvolvimento de sistemas web e desktop para captura de crédito e gestão de relatórios"),
				"Java");

		ResumeEntry reconciled = experienceOf(EntryFactReconciler.fromEditor(original()).apply(adapted(List.of(shuffled))))
				.getFirst();

		assertThat(reconciled.heading()).isEqualTo("Analista Desenvolvedor");
		assertThat(reconciled.subheading()).isEqualTo("CWI Software | Porto Alegre");
		assertThat(reconciled.bullets()).isEqualTo(shuffled.bullets());
		assertThat(reconciled.technologies()).isEqualTo("Java");
	}

	@Test
	void undoesPeriodsSwappedBetweenJobsEvenWhenTheAiReorderedThem() {
		ResumeEntry acmeWithCwiPeriod = new ResumeEntry("Desenvolvedor Java", "08/2009 - 10/2014", "Acme | Curitiba", null,
				bullets("Manutenção de APIs REST em Java com Spring"), null);
		ResumeEntry cwiWithAcmePeriod = new ResumeEntry("Analista Desenvolvedor", "11/2014 - 03/2020",
				"CWI Software | Porto Alegre", null, bullets("Desenvolvimento de sistemas web e desktop para captura de crédito"),
				null);

		List<ResumeEntry> reconciled = experienceOf(EntryFactReconciler.fromEditor(original())
				.apply(adapted(List.of(acmeWithCwiPeriod, cwiWithAcmePeriod))));

		assertThat(reconciled).extracting(ResumeEntry::heading).containsExactly("Desenvolvedor Java", "Analista Desenvolvedor");
		assertThat(reconciled).extracting(ResumeEntry::period).containsExactly("11/2014 - 03/2020", "08/2009 - 10/2014");
	}

	@Test
	void keepsTheEducationExactlyAsTheCandidateFilledIt() {
		ResumeEntry shuffled = new ResumeEntry("CNEC / Facensa", "01/2002 - 11/2012", "Aluno destaque (TCC)",
				"Bacharelado - Sistemas de Informação", List.of(), null);
		StructuredResume adapted = new StructuredResume("Ana", null, List.of(section(ResumeSectionSemanticType.EDUCATION,
				List.of(shuffled))));

		StructuredResume reconciled = EntryFactReconciler.fromEditor(original()).apply(adapted);

		assertThat(reconciled.sections().getFirst().entries()).containsExactly(ORIGINAL_FACENSA);
	}

	@Test
	void keepsTheAiSplitOfATitleTheParserCouldNotSeparate() {
		ResumeEntry parsed = new ResumeEntry("Analista Desenvolvedor — CWI Software", "08/2009 - 10/2014", null, null,
				bullets("Desenvolvimento de sistemas web"), null);
		ResumeEntry split = new ResumeEntry("Analista Desenvolvedor", "08/2009 - 10/2014", "CWI Software", null,
				bullets("Desenvolvimento de sistemas web"), null);
		StructuredResume parsedOriginal =
				new StructuredResume("Ana", null, List.of(section(ResumeSectionSemanticType.EXPERIENCE, List.of(parsed))));

		ResumeEntry reconciled =
				experienceOf(EntryFactReconciler.fromParsedText(parsedOriginal).apply(adapted(List.of(split)))).getFirst();

		assertThat(reconciled).isEqualTo(split);
	}

	@Test
	void discardsAWordTheAiAddedToTheTitleOfAParsedResume() {
		ResumeEntry parsed = new ResumeEntry("Analista Desenvolvedor — CWI Software", "08/2009 - 10/2014", null, null,
				bullets("Desenvolvimento de sistemas web"), null);
		ResumeEntry inflated = new ResumeEntry("Analista Desenvolvedor Sênior", "08/2009 - 10/2014", "CWI Software", null,
				bullets("Desenvolvimento de sistemas web"), null);
		StructuredResume parsedOriginal =
				new StructuredResume("Ana", null, List.of(section(ResumeSectionSemanticType.EXPERIENCE, List.of(parsed))));

		ResumeEntry reconciled =
				experienceOf(EntryFactReconciler.fromParsedText(parsedOriginal).apply(adapted(List.of(inflated)))).getFirst();

		assertThat(reconciled.heading()).isEqualTo("Analista Desenvolvedor — CWI Software");
		assertThat(reconciled.subheading()).isNull();
	}

	private static StructuredResume original() {
		return new StructuredResume("Ana", null, List.of(
				section(ResumeSectionSemanticType.EXPERIENCE, List.of(ORIGINAL_ACME, ORIGINAL_CWI)),
				section(ResumeSectionSemanticType.EDUCATION, List.of(ORIGINAL_FACENSA))));
	}

	private static StructuredResume adapted(List<ResumeEntry> experience) {
		return new StructuredResume("Ana", null, List.of(section(ResumeSectionSemanticType.EXPERIENCE, experience)));
	}

	private static List<ResumeEntry> experienceOf(StructuredResume content) {
		return content.sections().stream()
				.filter(section -> section.semanticType() == ResumeSectionSemanticType.EXPERIENCE)
				.findFirst()
				.orElseThrow()
				.entries();
	}

	private static ResumeSection section(ResumeSectionSemanticType type, List<ResumeEntry> entries) {
		return new ResumeSection(type.name(), type, ResumeSectionKind.ENTRIES, null, List.of(), List.of(), entries);
	}

	private static List<List<TextSpan>> bullets(String... texts) {
		return java.util.Arrays.stream(texts).map(text -> List.of(new TextSpan(text, false))).toList();
	}
}
