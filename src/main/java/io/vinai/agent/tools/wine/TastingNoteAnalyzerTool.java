package io.vinai.agent.tools.wine;

import io.vinai.domain.model.TastingNote;
import io.vinai.domain.repository.TastingNoteRepository;
import io.vinai.domain.repository.WineRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Tool: analyze_tasting_notes
 * Aggregates and summarizes tasting notes from multiple critics.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TastingNoteAnalyzerTool {

    private final WineRepository wineRepository;
    private final TastingNoteRepository tastingNoteRepository;
    private final AnthropicChatModel chatModel;

    @Tool(name = "analyze_tasting_notes",
          description = "Fetch and analyze tasting notes for a wine from multiple critics. " +
                        "Returns a synthesized flavor profile, key aromas, palate characteristics, " +
                        "finish description, and agreement level among critics.")
    public Map<String, Object> analyzeTastingNotes(
            @ToolParam(description = "Wine name to analyze") String wineName,
            @ToolParam(description = "Producer name (optional)") String producer,
            @ToolParam(description = "Vintage year (optional)") Integer vintage
    ) {
        log.info("Analyzing tasting notes for: {}", wineName);

        var wines = wineRepository.searchByNameOrProducer(wineName);
        if (wines.isEmpty()) {
            return Map.of(
                    "wineName", wineName,
                    "found", false,
                    "message", "No tasting notes found. This wine may not be in our database yet."
            );
        }

        var wine = wines.get(0);
        List<TastingNote> notes = tastingNoteRepository.findByWineIdOrderByScoreDesc(wine.getId());

        if (notes.isEmpty()) {
            return Map.of(
                    "wineName", wine.getName(),
                    "found", true,
                    "notesAvailable", false,
                    "message", "Wine found but no tasting notes available yet."
            );
        }

        // Aggregate flavor descriptors across all notes
        List<String> allNoseNotes = notes.stream()
                .filter(n -> n.getNoseNotes() != null)
                .flatMap(n -> n.getNoseNotes().stream())
                .distinct()
                .limit(10)
                .collect(Collectors.toList());

        List<String> allPalateNotes = notes.stream()
                .filter(n -> n.getPalateNotes() != null)
                .flatMap(n -> n.getPalateNotes().stream())
                .distinct()
                .limit(10)
                .collect(Collectors.toList());

        List<String> allFinishNotes = notes.stream()
                .filter(n -> n.getFinishNotes() != null)
                .flatMap(n -> n.getFinishNotes().stream())
                .distinct()
                .limit(5)
                .collect(Collectors.toList());

        // Use LLM to synthesize a cohesive description
        String synthesizedNote = synthesizeNotes(notes, wine.getName());

        double avgScore = notes.stream()
                .filter(n -> n.getScore() != null)
                .mapToInt(TastingNote::getScore)
                .average()
                .orElse(0);

        int criticsAgreeing = (int) notes.stream()
                .filter(n -> n.getScore() != null && n.getScore() >= 90)
                .count();

        return Map.of(
                "wineName", wine.getName(),
                "producer", wine.getProducer(),
                "vintage", wine.getVintageYear() != null ? wine.getVintageYear() : "NV",
                "averageScore", Math.round(avgScore * 10.0) / 10.0,
                "notesAnalyzed", notes.size(),
                "criticsRating90Plus", criticsAgreeing,
                "noseProfile", allNoseNotes,
                "palateProfile", allPalateNotes,
                "finishCharacteristics", allFinishNotes,
                "synthesizedDescription", synthesizedNote
        );
    }

    private String synthesizeNotes(List<TastingNote> notes, String wineName) {
        if (notes.isEmpty()) return "No notes available.";

        String notesText = notes.stream()
                .limit(5)
                .map(n -> String.format("[%s, %d pts]: %s", n.getSource(), n.getScore() != null ? n.getScore() : 0, n.getNoteText()))
                .collect(Collectors.joining("\n"));

        String prompt = """
                Synthesize these tasting notes for %s into a single cohesive 2-3 sentence description
                that captures the wine's character. Be specific and use sensory language.

                Notes:
                %s
                """.formatted(wineName, notesText);

        return chatModel.call(new Prompt(new UserMessage(prompt)))
                .getResult().getOutput().getText();
    }
}
