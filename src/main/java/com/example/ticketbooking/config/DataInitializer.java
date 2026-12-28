package com.example.ticketbooking.config;

import com.example.ticketbooking.dto.EventDTO;
import com.example.ticketbooking.dto.LeagueDTO;
import com.example.ticketbooking.repository.EventRepository;
import com.example.ticketbooking.repository.LeagueRepository;
import com.example.ticketbooking.service.EventService;
import com.example.ticketbooking.service.LeagueService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Component
public class DataInitializer implements CommandLineRunner {

        private static final Logger logger = LoggerFactory.getLogger(DataInitializer.class);

        private final EventService eventService;
        private final EventRepository eventRepository;
        private final LeagueService leagueService;
        private final LeagueRepository leagueRepository;

        public DataInitializer(EventService eventService, EventRepository eventRepository,
                        LeagueService leagueService, LeagueRepository leagueRepository) {
                this.eventService = eventService;
                this.eventRepository = eventRepository;
                this.leagueService = leagueService;
                this.leagueRepository = leagueRepository;
        }

        @Override
        public void run(String... args) throws Exception {

                if (leagueRepository.count() == 0) {
                        createLeagues();
                }
                if (eventRepository.count() == 0) {
                        createFootballEvents();
                }
        }

        private void createLeagues() {
                LeagueDTO premierLeague = new LeagueDTO(
                                null,
                                "Premier League",
                                "The Premier League is the top level of the English football league system. Contested by 20 clubs, it operates on a system of promotion and relegation with the English Football League.",
                                "England",
                                1992,
                                "https://upload.wikimedia.org/wikipedia/id/f/f2/Premier_League_Logo.svg",
                                "https://upload.wikimedia.org/wikipedia/id/f/f2/Premier_League_Logo.svg",
                                20,
                                "August",
                                "May",
                                "ACTIVE",
                                null,
                                null);
                leagueService.createLeague(premierLeague);

                LeagueDTO laLiga = new LeagueDTO(
                                null,
                                "La Liga",
                                "La Liga is the men's top professional football division of the Spanish football league system. It is contested by 20 teams, with the three lowest-placed teams relegated to the Segunda División.",
                                "Spain",
                                1929,
                                "https://upload.wikimedia.org/wikipedia/commons/5/54/LaLiga_EA_Sports_2023_Vertical_Logo.svg",
                                "https://upload.wikimedia.org/wikipedia/commons/5/54/LaLiga_EA_Sports_2023_Vertical_Logo.svg",
                                20,
                                "August",
                                "May",
                                "ACTIVE",
                                null,
                                null);
                leagueService.createLeague(laLiga);

                LeagueDTO bundesliga = new LeagueDTO(
                                null,
                                "Bundesliga",
                                "The Bundesliga is a professional association football league in Germany. At the top of the German football league system, the Bundesliga is Germany's primary football competition.",
                                "Germany",
                                1963,
                                "https://upload.wikimedia.org/wikipedia/en/d/df/Bundesliga_logo_%282017%29.svg",
                                "https://upload.wikimedia.org/wikipedia/en/d/df/Bundesliga_logo_%282017%29.svg",
                                18,
                                "August",
                                "May",
                                "ACTIVE",
                                null,
                                null);
                leagueService.createLeague(bundesliga);

                LeagueDTO serieA = new LeagueDTO(
                                null,
                                "Serie A",
                                "Serie A is a professional league competition for football clubs located at the top of the Italian football league system and the winner is awarded the Coppa Campioni d'Italia.",
                                "Italy",
                                1898,
                                "https://upload.wikimedia.org/wikipedia/id/2/25/Serie_A_ENILIVE_logo.png",
                                "https://upload.wikimedia.org/wikipedia/id/2/25/Serie_A_ENILIVE_logo.png",
                                20,
                                "August",
                                "May",
                                "ACTIVE",
                                null,
                                null);
                leagueService.createLeague(serieA);

                LeagueDTO ligue1 = new LeagueDTO(
                                null,
                                "Ligue 1",
                                "Ligue 1 is a French professional league for men's association football clubs. At the top of the French football league system, it is the country's primary football competition.",
                                "France",
                                1932,
                                "https://upload.wikimedia.org/wikipedia/commons/a/a0/Ligue_1_2024_Logo.png",
                                "https://upload.wikimedia.org/wikipedia/commons/a/a0/Ligue_1_2024_Logo.png",
                                20,
                                "August",
                                "May",
                                "ACTIVE",
                                null,
                                null);
                leagueService.createLeague(ligue1);

                LeagueDTO championsLeague = new LeagueDTO(
                                null,
                                "UEFA Champions League",
                                "The UEFA Champions League is an annual club football competition organised by the Union of European Football Associations and contested by top-division European clubs.",
                                "Europe",
                                1955,
                                "https://upload.wikimedia.org/wikipedia/commons/b/b5/UEFA_logo.svg",
                                "https://upload.wikimedia.org/wikipedia/commons/b/b5/UEFA_logo.svg",
                                32,
                                "September",
                                "May",
                                "ACTIVE",
                                null,
                                null);
                leagueService.createLeague(championsLeague);

                logger.info("Seeded default FootballTix leagues");
        }

        private void createFootballEvents() {
                // Get league IDs
                Long premierLeagueId = leagueRepository.findByName("Premier League").map(l -> l.getId()).orElse(1L);
                Long laLigaId = leagueRepository.findByName("La Liga").map(l -> l.getId()).orElse(2L);
                Long bundesligaId = leagueRepository.findByName("Bundesliga").map(l -> l.getId()).orElse(3L);
                Long serieAId = leagueRepository.findByName("Serie A").map(l -> l.getId()).orElse(4L);
                Long ligue1Id = leagueRepository.findByName("Ligue 1").map(l -> l.getId()).orElse(5L);
                Long championsLeagueId = leagueRepository.findByName("UEFA Champions League").map(l -> l.getId())
                                .orElse(6L);

                EventDTO event1 = new EventDTO(
                                null,
                                "Manchester United vs Liverpool",
                                "The biggest rivalry in English football! Watch the Red Devils take on the Reds in this epic Premier League clash. "
                                                +
                                                "Old Trafford will be electric as these two historic clubs battle for supremacy. "
                                                +
                                                "Don't miss this classic encounter between two of England's most successful clubs!",
                                "Old Trafford, Manchester",
                                LocalDateTime.now().plusDays(15).withHour(16).withMinute(30),
                                75000,
                                new BigDecimal("1500000.00"),
                                "https://upload.wikimedia.org/wikipedia/commons/c/cf/2009-3-14_ManUtd_vs_LFC_Ronaldo_Tackling.JPG",
                                premierLeagueId);
                eventService.createEvent(event1);

                EventDTO event2 = new EventDTO(
                                null,
                                "Chelsea vs Arsenal",
                                "London derby at its finest! Chelsea host Arsenal in a Premier League showdown that promises goals and drama. "
                                                +
                                                "Stamford Bridge will be packed as these London giants fight for crucial points. "
                                                +
                                                "Experience the passion of London football at its best!",
                                "Stamford Bridge, London",
                                LocalDateTime.now().plusDays(21).withHour(15).withMinute(0),
                                40000,
                                new BigDecimal("1200000.00"),
                                "https://upload.wikimedia.org/wikipedia/commons/4/4b/Chelsea_vs._Arsenal%2C_29_May_2019_13.jpg",
                                premierLeagueId);
                eventService.createEvent(event2);

                EventDTO event3 = new EventDTO(
                                null,
                                "Manchester City vs Tottenham",
                                "Premier League title contenders clash! Manchester City face Tottenham in a match that could decide the title race. "
                                                +
                                                "The Etihad Stadium will witness top-class football as these two attacking teams go head-to-head. "
                                                +
                                                "A must-watch match for any football fan!",
                                "Etihad Stadium, Manchester",
                                LocalDateTime.now().plusDays(22).withHour(14).withMinute(0),
                                55000,
                                new BigDecimal("1100000.00"),
                                "https://upload.wikimedia.org/wikipedia/commons/8/8e/Free_Kick_Discussion_%2836593751686%29.jpg",
                                premierLeagueId);
                eventService.createEvent(event3);

                EventDTO event4 = new EventDTO(
                                null,
                                "Real Madrid vs Barcelona",
                                "El Clásico! The most prestigious match in world football. Real Madrid host Barcelona in this legendary La Liga encounter. "
                                                +
                                                "The Santiago Bernabéu will be packed with 90,000 fans as these Spanish giants battle for supremacy. "
                                                +
                                                "Witness football history in the making!",
                                "Santiago Bernabéu, Madrid",
                                LocalDateTime.now().plusDays(25).withHour(20).withMinute(0),
                                90000,
                                new BigDecimal("2500000.00"),
                                "https://img.okezone.com/content/2020/12/08/261/2323551/senang-bisa-saksikan-pertarungan-messi-vs-ronaldo-bonucci-mereka-alien-QAcg70oLzn.jpg",
                                laLigaId);
                eventService.createEvent(event4);

                EventDTO event5 = new EventDTO(
                                null,
                                "Atletico Madrid vs Sevilla",
                                "Madrid derby action! Atletico Madrid take on Sevilla in an exciting La Liga match. " +
                                                "The Wanda Metropolitano will be rocking as these two competitive teams fight for European spots. "
                                                +
                                                "Experience the passion of Spanish football!",
                                "Wanda Metropolitano, Madrid",
                                LocalDateTime.now().plusDays(18).withHour(19).withMinute(30),
                                68000,
                                new BigDecimal("950000.00"),
                                "https://english.ahram.org.eg/Media/News/2023/12/23/41_2023-638389580607985899-798.jpg",
                                laLigaId);
                eventService.createEvent(event5);

                // Bundesliga Matches
                EventDTO event6 = new EventDTO(
                                null,
                                "Bayern Munich vs Borussia Dortmund",
                                "Der Klassiker! Germany's biggest rivalry. Bayern Munich face Borussia Dortmund in this Bundesliga classic. "
                                                +
                                                "The Allianz Arena will be packed as these German powerhouses battle for the title. "
                                                +
                                                "Witness the best of German football!",
                                "Allianz Arena, Munich",
                                LocalDateTime.now().plusDays(30).withHour(20).withMinute(30),
                                75000,
                                new BigDecimal("1800000.00"),
                                "https://assets-bundesliga-com.translate.goog/contender/2025/3/1920-1080-max.jpg?fit=1140,https://www-bundesliga-com.translate.goog/en/bundesliga/news/1140?_x_tr_sl%3Den&_x_tr_sl=en&_x_tr_tl=id&_x_tr_hl=id&_x_tr_pto=imgs",
                                bundesligaId);
                eventService.createEvent(event6);

                EventDTO event7 = new EventDTO(
                                null,
                                "RB Leipzig vs Bayer Leverkusen",
                                "Top Bundesliga clash! RB Leipzig host Bayer Leverkusen in an exciting match between two rising German clubs. "
                                                +
                                                "The Red Bull Arena will witness fast-paced, attacking football. " +
                                                "Don't miss this thrilling encounter!",
                                "Red Bull Arena, Leipzig",
                                LocalDateTime.now().plusDays(12).withHour(17).withMinute(30),
                                47000,
                                new BigDecimal("850000.00"),
                                "https://assets.bundesliga.com/contender/2025/0/SMCS_Team-H2H_RBLB04_16-9.jpg?crop=285px,0px,1350px,1080px&fit=540,540",
                                bundesligaId);
                eventService.createEvent(event7);

                // Serie A Matches
                EventDTO event8 = new EventDTO(
                                null,
                                "AC Milan vs Inter Milan",
                                "Derby della Madonnina! The Milan derby is one of football's greatest spectacles. " +
                                                "AC Milan face Inter Milan in this Serie A classic at the iconic San Siro. "
                                                +
                                                "Experience the passion and intensity of Italian football's biggest rivalry!",
                                "San Siro, Milan",
                                LocalDateTime.now().plusDays(28).withHour(20).withMinute(45),
                                80000,
                                new BigDecimal("1650000.00"),
                                "https://asset-2.tstatic.net/bangka/foto/bank/images/2024021-ac-Milan-vs-Inter-Milan.jpg",
                                serieAId);
                eventService.createEvent(event8);

                EventDTO event9 = new EventDTO(
                                null,
                                "Juventus vs Napoli",
                                "Italian football giants clash! Juventus host Napoli in a Serie A match that could decide the title race. "
                                                +
                                                "The Allianz Stadium will be packed as these two historic clubs battle for supremacy. "
                                                +
                                                "Witness the best of Italian football!",
                                "Allianz Stadium, Turin",
                                LocalDateTime.now().plusDays(35).withHour(20).withMinute(30),
                                41000,
                                new BigDecimal("1350000.00"),
                                "https://asset-2.tstatic.net/medan/foto/bank/originals/Napoli-vs-juventus-link.jpg",
                                serieAId);
                eventService.createEvent(event9);

                // Ligue 1 Matches
                EventDTO event10 = new EventDTO(
                                null,
                                "Paris Saint-Germain vs Marseille",
                                "Le Classique! France's biggest rivalry. PSG face Marseille in this Ligue 1 classic. " +
                                                "The Parc des Princes will be electric as these French giants battle for supremacy. "
                                                +
                                                "Experience the passion of French football!",
                                "Parc des Princes, Paris",
                                LocalDateTime.now().plusDays(32).withHour(21).withMinute(0),
                                48000,
                                new BigDecimal("1950000.00"),
                                "https://wp.clutchpoints.com/wp-content/uploads/2023/02/Ligue-1-Odds-Marseille-vs.-PSG-prediction-pick-how-to-watch.jpg?w=1200",
                                ligue1Id);
                eventService.createEvent(event10);

                EventDTO event11 = new EventDTO(
                                null,
                                "Lyon vs Monaco",
                                "French football excellence! Lyon host Monaco in an exciting Ligue 1 encounter. " +
                                                "The Groupama Stadium will witness top-class football as these competitive teams battle for European spots. "
                                                +
                                                "Don't miss this thrilling match!",
                                "Groupama Stadium, Lyon",
                                LocalDateTime.now().plusDays(19).withHour(20).withMinute(0),
                                59000,
                                new BigDecimal("1050000.00"),
                                "https://www.thesun.co.uk/wp-content/uploads/2017/10/sport-preview-lyon.jpg?w=620",
                                ligue1Id);
                eventService.createEvent(event11);
                // Champions League Matches
                EventDTO event12 = new EventDTO(
                                null,
                                "Real Madrid vs Manchester City",
                                "Champions League Quarter-Final! European football's elite clash as Real Madrid face Manchester City. "
                                                +
                                                "The Santiago Bernabéu will host this epic Champions League encounter. "
                                                +
                                                "Witness the best of European football in this must-see match!",
                                "Santiago Bernabéu, Madrid",
                                LocalDateTime.now().plusDays(45).withHour(21).withMinute(0),
                                90000,
                                new BigDecimal("3500000.00"),
                                "https://img2.beritasatu.com/cache/beritasatu/480x310-2/2023/05/1683603654-910x580.webp",
                                championsLeagueId);
                eventService.createEvent(event12);

                logger.info("Seeded default FootballTix match events");
        }
}