package ru.campus.portal.service;

import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.config.PortalMessages;

@Service
public class CampusAssistantService {
    public static final int MAX_MESSAGE = 1200;
    private static final Pattern PRIVATE = Pattern.compile(
            "(?iu)@|https?://|\\b\\d{6,}\\b|(?:\\+?\\d[ ()-]*){9,}|password|парол|api[_ -]?key|bearer |private key|персональн|student id|паспорт|telephone|номер телефона|my name is|меня зовут|full name|фио|student record|other student|другого студента|(?-i:[А-ЯЁҢӨҮA-Z][а-яёңөүa-z]{2,} [А-ЯЁҢӨҮA-Z][а-яёңөүa-z]{2,} [А-ЯЁҢӨҮA-Z][а-яёңөүa-z]{2,})|(?:student named|grades of|оценки студента|данные студента|сырсөз|жеке маалымат|менин|менде|студенттин|бааларым|жадыбалым|карызым|төлөмүм|катышуум|сабактарым)");
    private final GeminiService gemini;
    private final LocalFaqService local;
    private final Clock clock;
    private final int dailyBudget;
    private final Semaphore slots = new Semaphore(3);
    private final Map<Long,Integer> users = new HashMap<>();
    private long minute = -1;
    private long day = -1;
    private int used;

    @Autowired
    public CampusAssistantService(GeminiService gemini, LocalFaqService local,
                                  @Value("${campus.gemini.daily-budget:100}") int dailyBudget) {
        this(gemini, local, dailyBudget, Clock.systemUTC());
    }

    CampusAssistantService(GeminiService gemini, LocalFaqService local, int dailyBudget, Clock clock) {
        this.gemini = gemini;
        this.local = local;
        this.dailyBudget = Math.max(0, dailyBudget);
        this.clock = clock;
    }

    public record Reply(String reply, String source, GeminiService.Reason reason) {
        public Reply(String reply, String source) { this(reply, source, GeminiService.Reason.NONE); }
    }
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CampusAssistantService.class);
    private static final Pattern ACADEMIC = Pattern.compile(
            "(?iu)(grade|mark|schedule|timetable|attendance|balance|tuition|debt|course|assignment|gpa|оцен|балл|расписан|посещаем|долг|оплат|контракт|курс|задани|успеваем|баа|жадыбал|катыш|карыз|төлөм|сабак|тапшырм|кредит)");
    private static final Pattern OWN = Pattern.compile(
            "(?iu)(\\b(my|mine|our)\\b|мой|моя|мое|моё|мои|моих|моем|моём|свои|свою|своих|своем|мою|моих|моим|мне|мной|did I|do I have|for me|у меня|мне поставили|я должен|я пропустил|менин|менде|мага|бааларым|жадыбалым|карызым|төлөмүм|катышуум|сабактарым)");
    private static final Pattern PORTAL = Pattern.compile(
            "(?iu)(campus portal|your portal|in the portal|в портале|портал[аеу]?\\b|раздел[еа]?\\b|в кабинете|порталда|бөлүм|how (do|can) I (view|see|open|find)|where (can|do) I (view|see|find)|как (посмотреть|открыть|найти|проверить) (мои |свои )?(оцен|расписан|посещаем|оплат|задани))");
    public static final class Conversation {
        private final java.util.ArrayList<GeminiService.Turn> history = new java.util.ArrayList<>();
        private final Semaphore active = new Semaphore(1);
        private long lastTurn;
        private long epoch;
        public synchronized void clear() { history.clear(); epoch++; }
    }

    public Reply ask(String message, boolean externalConsent, PortalUserDetails user, Conversation conversation) {
        boolean english = LocalFaqService.english(message);
        if (!reserveUser(user.id())) {
            return new Reply(PortalMessages.get("faq.limit"), "limit");
        }
        // Portal records and navigation always stay local, including when consent is enabled.
        boolean portalRequest = (OWN.matcher(message).find() && ACADEMIC.matcher(message).find())
                || (PORTAL.matcher(message).find() && ACADEMIC.matcher(message).find())
                || message.toLowerCase(Locale.ROOT).contains("campus portal");
        if (portalRequest) {
            String answer = local.match(message, user);
            return answer != null ? new Reply(answer, "local") : fallback(english, GeminiService.Reason.PRIVATE_REQUEST, null);
        }
        if (privateText(message, user)) return fallback(english, GeminiService.Reason.PRIVATE_REQUEST, null);
        if (!externalConsent) return fallback(english, GeminiService.Reason.NO_CONSENT, local.match(message, user));
        if (!gemini.available()) return fallback(english, gemini.configurationReason(), local.match(message, user));
        if (!conversation.active.tryAcquire()) return busy(english);
        try {
            if (!slots.tryAcquire()) return busy(english);
            try {
                if (!reserveBudget()) return fallback(english, GeminiService.Reason.LOCAL_BUDGET, local.match(message, user));
                List<GeminiService.Turn> history;
                long epoch;
                synchronized (conversation) {
                    if (clock.millis() - conversation.lastTurn > 15 * 60_000L) conversation.clear();
                    history = List.copyOf(conversation.history);
                    epoch = conversation.epoch;
                }
                var result = gemini.answer(history, message);
                return switch (result.status()) {
                    case BLOCKED -> new Reply(PortalMessages.get("faq.blocked"), "blocked");
                    case UNAVAILABLE -> fallback(english, result.reason(), local.match(message, user));
                    case ANSWER -> {
                        synchronized (conversation) {
                            if (epoch == conversation.epoch) {
                                conversation.history.add(new GeminiService.Turn("user", message));
                                conversation.history.add(new GeminiService.Turn("model", result.text()));
                                while (conversation.history.size() > 4) conversation.history.subList(0, 2).clear();
                                conversation.lastTurn = clock.millis();
                            }
                        }
                        yield new Reply(result.text(), "gemini");
                    }
                };
            } finally {
                slots.release();
            }
        } finally {
            conversation.active.release();
        }
    }

    private static boolean privateText(String text, PortalUserDetails user) {
        if (PRIVATE.matcher(text).find()) return true;
        String lower = text.toLowerCase(Locale.ROOT);
        for (String identity : new String[]{user.fullName(), user.username(), user.groupName(), user.password()}) {
            if (identity != null && identity.length() >= 2 && lower.contains(identity.toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }

    private synchronized boolean reserveUser(long user) {
        long current = clock.millis() / 60_000;
        if (minute != current) { users.clear(); minute = current; }
        if (users.size() >= 10_000 && !users.containsKey(user)) return false;
        if (users.getOrDefault(user, 0) >= 6) return false;
        users.merge(user, 1, Integer::sum);
        return true;
    }

    private synchronized boolean reserveBudget() {
        long current = clock.millis() / 86_400_000;
        if (day != current) { used = 0; day = current; }
        if (used >= dailyBudget) return false;
        used++;
        return true;
    }

    private static Reply busy(boolean english) {
        return new Reply(PortalMessages.get("faq.busy"), "limit");
    }

    private static Reply fallback(boolean english, GeminiService.Reason reason, String localAnswer) {
        LOG.info("Campus AI fallback reason={}", reason);
        String text = localAnswer != null ? localAnswer : PortalMessages.get("faq.fallback");
        return new Reply(text, "fallback", reason == null ? GeminiService.Reason.PROVIDER_ERROR : reason);
    }
}
