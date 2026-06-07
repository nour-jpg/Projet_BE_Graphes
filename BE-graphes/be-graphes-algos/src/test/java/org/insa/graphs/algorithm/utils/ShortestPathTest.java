package org.insa.graphs.algorithm.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import org.junit.Test;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.FileInputStream;
import java.util.List;
import java.util.Random;

import org.insa.graphs.algorithm.ArcInspectorFactory;
import org.insa.graphs.algorithm.shortestpath.AStarAlgorithm;
import org.insa.graphs.algorithm.shortestpath.BellmanFordAlgorithm;
import org.insa.graphs.algorithm.shortestpath.DijkstraAlgorithm;
import org.insa.graphs.algorithm.shortestpath.ShortestPathData;
import org.insa.graphs.algorithm.shortestpath.ShortestPathSolution;
import org.insa.graphs.model.Arc;
import org.insa.graphs.model.Graph;
import org.insa.graphs.model.Path;
import org.insa.graphs.model.io.BinaryGraphReader;
import org.insa.graphs.model.io.BinaryPathReader;
import org.insa.graphs.model.io.GraphReader;
import org.insa.graphs.model.io.PathReader;


import org.insa.graphs.algorithm.AbstractSolution.Status;


public class ShortestPathTest {


    private static final String MAP_DIR  ="/mnt/commetud/3eme Annee MIC/Graphes-et-Algorithmes/Maps/";
    private static final String PATH_DIR = "/mnt/commetud/3eme Annee MIC/Graphes-et-Algorithmes/Paths/";


    private static final int FILTER_ALL_DISTANCE     = 0; // tout, cout = distance
    private static final int FILTER_CAR_DISTANCE     = 1; // voitures seulement, cout = distance
    private static final int FILTER_ALL_TIME         = 2; // tout, cout = temps
    private static final int FILTER_PEDESTRIAN_TIME  = 3; // pietons, cout = temps

    //seuil pour les comparaisons des couts 
    private static final double COST_DELTA = 20;



    private static class TestScenario {
        final String mapFile;
        final String pathFile;   
        final int    filterIndex;
        final int    origin;
        final int    dest;
        final boolean compareWithBellman; //true pour petit graphe seulement 

        TestScenario(String mapFile, String pathFile,
                     int filterIndex, int origin, int dest,
                     boolean compareWithBellman) {
            this.mapFile            = mapFile;
            this.pathFile           = pathFile;
            this.filterIndex        = filterIndex;
            this.origin             = origin;
            this.dest               = dest;
            this.compareWithBellman = compareWithBellman;
        }


        TestScenario(String mapFile, int filterIndex, int origin, int dest) {
           this(mapFile, null, filterIndex, origin, dest, false);
        }

        @Override
        public String toString() {
            return String.format("%s [filter=%d] %d -> %d",
                mapFile, filterIndex, origin, dest);
        }
    }

   //chargement du graphe
    private static Graph loadGraph(String mapFile) throws Exception {
        try (GraphReader reader = new BinaryGraphReader(new DataInputStream(new BufferedInputStream(new FileInputStream(mapFile))))) {
            return reader.read();
        }
    }
    //chargement du chemin de reference
    private static Path loadReferencePath(String pathFile, Graph graph) throws Exception {
        try (PathReader reader = new BinaryPathReader(new DataInputStream( new BufferedInputStream(new FileInputStream(pathFile))))) {
            return reader.readPath(graph);
        }
    }

    //calcul de cout selon le filtre choisi
    private static double computeCost(Path path, int filterIndex) {
        // fitre 0 ou 1 => distance , filtre 2 ou 3 => temps
        return (filterIndex == 0 || filterIndex == 1)
            ? path.getLength()
            : path.getMinimumTravelTime();
    }


    /********************************METHODES GENERIQUES POUR LES TESTS***********************************************/

    /**
    * Méthode générique centrale de la suite de tests.
    * Elle prend en paramètre un scénario (carte, origine, destination, mode de coût)
    * et exécute automatiquement Dijkstra, A* et optionnellement Bellman-Ford si petit graphe.
    * On distingue 3 cas: chemin de cout nul(origine==destination), chemin inexistant et chemin existant.
    */
    private void testScenario(TestScenario s) throws Exception {

        Graph graph = loadGraph(s.mapFile);

        ShortestPathData data = new ShortestPathData(
            graph,
            graph.get(s.origin),
            graph.get(s.dest),
            ArcInspectorFactory.getAllFilters().get(s.filterIndex)
        );

        // Exécution des algorithmes
        ShortestPathSolution solDijkstra = new DijkstraAlgorithm(data).run();
        ShortestPathSolution solAStar    = new AStarAlgorithm(data).run();
        ShortestPathSolution solBellman  = s.compareWithBellman
            ? new BellmanFordAlgorithm(data).run()
            : null;

        boolean originEqualsDestination = (s.origin == s.dest);

        // CAS 1: origine = destination => cout=0
        // soit il retourne OPTIMAL avec un path vide
        // soit il retourne INFEASIBLE avec O arc = aucun chemin, 
        if (originEqualsDestination) {
            assertCheminCoutNulOrInfeasible(solDijkstra, s, "Dijkstra");
            assertCheminCoutNulOrInfeasible(solAStar,    s, "A*");
            if (solBellman != null)
                assertCheminCoutNulOrInfeasible(solBellman, s, "Bellman-Ford");
            return;
        }

        // CAS 2: chemin inexistant => statut INFEASIBLE attendu
        if (solDijkstra.getStatus() == Status.INFEASIBLE) {
            assertEquals("A* doit aussi être INFEASIBLE",
                Status.INFEASIBLE, solAStar.getStatus());
            if (solBellman != null)
                assertEquals("Bellman-Ford doir aussi être INFEASIBLE",
                    Status.INFEASIBLE, solBellman.getStatus());
            return;
        }

        // CAS 3 : chemin existant alors
        // Dijkstra et A* devraient avoir le statut OPTIMAL
        assertEquals("Dijkstra devrait être OPTIMAL pour " + s, Status.OPTIMAL, solDijkstra.getStatus());
        assertEquals("A* devrait être OPTIMAL pour " + s, Status.OPTIMAL, solAStar.getStatus());

        Path pathDijkstra = solDijkstra.getPath();
        Path pathAStar    = solAStar.getPath();

        //Les chemins doivent être valides quand même
        assertTrue("Dijkstra : chemin pas valide pour " + s, pathDijkstra.isValid());
        assertTrue("A* : chemin pas valide pour" + s, pathAStar.isValid());

        //Calculer coût Dijkstra et A*
        double costDijkstra = computeCost(pathDijkstra, s.filterIndex);
        double costAStar    = computeCost(pathAStar,    s.filterIndex);

        //Dijkstra == A* (sur tous les scénarios)
        assertEquals("Dijkstra et A* devraient donner le même coût pour " + s, costDijkstra, costAStar, COST_DELTA);

        //Comparaison avec Bellman-Ford pour seulement les petits graphes 
        if (solBellman != null) {
            //Vérification du statut de bellamn-ford
            assertEquals("Bellman-Ford devrait être OPTIMAL pour " + s, Status.OPTIMAL, solBellman.getStatus());

            //validité du chemin retourné par Bellman-Ford
            Path pathBellman = solBellman.getPath();
            assertTrue("la validité de chemin retourné par Bellman-Ford a échoué pour " + s, pathBellman.isValid());

            //Bellman-Ford==Dijkstra==A*
            double costBellman = computeCost(pathBellman, s.filterIndex);
            assertEquals("cout de Dijkstra différent de Bellman-Ford pour " + s, costBellman, costDijkstra, COST_DELTA);
            assertEquals("cout de A* différent de Bellman-Ford pour " + s, costBellman, costAStar, COST_DELTA);
        }

        //On compare avec le cout du expectedpath
        //SI il y en a 
        if (s.pathFile != null) {
            Path expectedPath = loadReferencePath(s.pathFile, graph);
            double expectedCost = computeCost(expectedPath, s.filterIndex);

            assertEquals("cout de Dijkstra différent du coût du chemin de référence pour " + s, expectedCost, costDijkstra, COST_DELTA);
            assertEquals("cout de A* différent du coût du chemin de référence pour " + s, expectedCost, costAStar, COST_DELTA);
            if (solBellman != null) {
                double costBellman = computeCost(solBellman.getPath(), s.filterIndex);
                assertEquals("cout Bellman-Ford différent du chemin de référence pour " + s, expectedCost, costBellman, COST_DELTA);
            }
        }
    }

    
    private void assertCheminCoutNulOrInfeasible(ShortestPathSolution sol, TestScenario s, String algoName) {
        //Soit le statut est INFEASIBLE
        if (sol.getStatus() == Status.INFEASIBLE) return;
        
        //Soit le statut est OPTIMAL, à ce moment-là un cout nul est attendu

        //Vérifier le statut OPTIMAM
        assertEquals(algoName + " : statut attendu OPTIMAL pour " + s,
            Status.OPTIMAL, sol.getStatus());
        
        //Vérifier le coût nul
        if (sol.getPath()!= null) {
            assertEquals(algoName + " : cout attendu 0 pour " + s, 0.0, computeCost(sol.getPath(), s.filterIndex), COST_DELTA);
        }
    }

    
    /**
    * Méthode générique pour vérifier l'inégalité triangulaire :
    * le coût du chemin direct A-C doit être inférieur ou égal
    * au coût du détour A-B + B-C.
    * Si ce n'est pas le cas, l'algorithme n'est pas optimal.
    */
    private void testInegaliteTriangulaire(Graph graph, int A, int B, int C, int filterIndex) throws ScenarioInapplicableException, Exception {

        // Construire les 3 chemins
        ShortestPathData dataAC = new ShortestPathData(graph, graph.get(A), graph.get(C),
            ArcInspectorFactory.getAllFilters().get(filterIndex));
        ShortestPathData dataAB = new ShortestPathData(graph, graph.get(A), graph.get(B),
            ArcInspectorFactory.getAllFilters().get(filterIndex));
        ShortestPathData dataBC = new ShortestPathData(graph, graph.get(B), graph.get(C),
            ArcInspectorFactory.getAllFilters().get(filterIndex));

        // Lancer Dijkstra sur les 3 chemins
        ShortestPathSolution solAC = new DijkstraAlgorithm(dataAC).run();
        ShortestPathSolution solAB = new DijkstraAlgorithm(dataAB).run();
        ShortestPathSolution solBC = new DijkstraAlgorithm(dataBC).run();

        // Si un des trois chemins n'existe pas, le test n'a pas de sens
        // on lève une exception pour skipper ce scénario sans faire échouer le test
        if (solAC.getStatus() != Status.OPTIMAL)
            throw new ScenarioInapplicableException(A, C, "chemin A-C inexistant");
        if (solAB.getStatus() != Status.OPTIMAL)
            throw new ScenarioInapplicableException(A, B, "chemin A-B inexistant");
        if (solBC.getStatus() != Status.OPTIMAL)
            throw new ScenarioInapplicableException(B, C, "chemin B-C inexistant");
        // Calculer les coûts de chaque chemin
        double coutAC = computeCost(solAC.getPath(), filterIndex);
        double coutAB = computeCost(solAB.getPath(), filterIndex);
        double coutBC = computeCost(solBC.getPath(), filterIndex);

        // Assertion principale
        assertTrue("Inégalité triangulaire pas juste ",coutAC <= coutAB + coutBC + COST_DELTA);
    }


    
    /**
    * Méthode générique pour vérifier le principe d'optimalité de Bellman :
    * tout sous-chemin d'un plus court chemin est lui-même un plus court chemin.
    * On vérifie que coutAC == coutAB + coutBC, où B est un nœud sur le chemin A-C.
    */
    private void testPrincipeOptimalite(Graph graph, int idA, int idB, int idC, int filterIndex) throws ScenarioInapplicableException, Exception {

        // Lancer Dijkstra sur le chemin complet A-C
        ShortestPathData dataAC = new ShortestPathData(graph, graph.get(idA), graph.get(idC),ArcInspectorFactory.getAllFilters().get(filterIndex));
        ShortestPathSolution solAC = new DijkstraAlgorithm(dataAC).run();
        if (solAC.getStatus() != Status.OPTIMAL)
            throw new ScenarioInapplicableException(idA, idC, "chemin A-C inexistant");


        // Lancer Dijkstra sur A-B et B-C séparément
        ShortestPathData dataAB = new ShortestPathData(graph, graph.get(idA), graph.get(idB),ArcInspectorFactory.getAllFilters().get(filterIndex));
        ShortestPathData dataBC = new ShortestPathData(graph, graph.get(idB), graph.get(idC),ArcInspectorFactory.getAllFilters().get(filterIndex));

        ShortestPathSolution solAB = new DijkstraAlgorithm(dataAB).run();
        ShortestPathSolution solBC = new DijkstraAlgorithm(dataBC).run();

        // Si un des sous-chemins n'existe pas, B n'est pas un point intermédiaire valide
        // on skippe ce scénario sans faire échouer le test
        if (solAB.getStatus() != Status.OPTIMAL)
            throw new ScenarioInapplicableException(idA, idB, "chemin A-B inexistant");
        if (solBC.getStatus() != Status.OPTIMAL)
            throw new ScenarioInapplicableException(idB, idC, "chemin B-C inexistant");

        // Récupérer les coûts
        double coutAC = computeCost(solAC.getPath(), filterIndex);
        double coutAB = computeCost(solAB.getPath(), filterIndex);
        double coutBC = computeCost(solBC.getPath(), filterIndex);

        // il faut que coutAC == coutAB + coutBC
        // car B est sur le chemin optiml donc les deux sous-chemins sont aussi optimaux
        assertEquals(
            "Principe d'optimalité pas respecté : le sous-chemin A-B ou B-C n'est pas optimal",coutAC, coutAB + coutBC, COST_DELTA
        );
    }


    

    /**
    * Méthode générique qui compare le nombre de noeuds explorés
    * entre Dijkstra et A* sur un même trajet, ainsi que leur coût final.
    * On n'assert pas sur le nombre de noeuds car A* n'explore pas
    * forcément moins de noeuds que Dijkstra (dépend du mode de coût
    * et de la taille du graphe). On vérifie uniquement que les coûts
    * sont identiques.
    */
    private void testNombreNoeudsExplores(Graph graph, int idOrigin, int idDest, int filterIndex) {

        ShortestPathData data = new ShortestPathData(
            graph,
            graph.get(idOrigin),
            graph.get(idDest),
            ArcInspectorFactory.getAllFilters().get(filterIndex)
        );



        //Lancer les deux algos
        DijkstraAlgorithm dijkstra = new DijkstraAlgorithm(data);
        AStarAlgorithm    aStar    = new AStarAlgorithm(data);

        ShortestPathSolution solDijkstra = dijkstra.run();
        ShortestPathSolution solAStar    = aStar.run();

        //Vérifier que les deux ont un chemin valide 
        assumeTrue(solDijkstra.getStatus() == Status.OPTIMAL);
        assumeTrue(solAStar.getStatus()    == Status.OPTIMAL);

        //AJOUTER UN GUETTEUR DANS DIJKSTRA ET ASTAR QUI COMPTENT LE NOMBRE DE NOEUDS MARQUES A CHAUQUE FOIS

        int nDijkstra = dijkstra.GetSommetsMarquesDijkstra();
        int nAStar    = aStar.GetSommetsMarquesAStar();

        //comparer le nombre de noeuds marqués par Dijkstra et A* sans faire d'assert
        //On va juste afficher à titre informatif

        System.out.println("Dijkstra : " + nDijkstra + " noeuds explorés");
        System.out.println("A*       : " + nAStar    + " noeuds explorés");

        //les deux algos doivent avoir le même coût
        double coutDijkstra = computeCost(solDijkstra.getPath(), filterIndex);
        double coutAStar    = computeCost(solAStar.getPath(),    filterIndex);

        assertEquals(
            "Dijkstra et A* donnent des coûts différents",coutDijkstra, coutAStar, COST_DELTA
        );
    }





    /***************************************DEBUT DES TESTS*********************************************************************/


    // un seul noeud
    // Scénario 1: Ranguil to Rangeuil (origine==destination) 
    // cout = 0
    @Test
    public void testInsaRangueilToRangueil_Distance() throws Exception {
        testScenario(new TestScenario(
            MAP_DIR  + "insa.mapgr",
            PATH_DIR + "path_fr31insa_rangueil_r2.path",
            FILTER_ALL_DISTANCE,
            552, 552,
            true  // compare avec Bellman-Ford
        ));
    } 

    // un chemin inexistant
    // Scénario 2 : INSA Rangueil to R2
    // en mode CAR_TIME
    // Le chemin doit être inexistant.
    // Comparaison avec Bellman-Ford activée (petite carte).
    
    @Test
    public void testInsaRangueilToR2_TimeCar() throws Exception {
        testScenario(new TestScenario(
            MAP_DIR + "insa.mapgr",
            PATH_DIR + "path_fr31insa_rangueil_r2.path",
            FILTER_CAR_DISTANCE,
            552, 526,
            true
        ));
    } 
    
    
    // trajet court
    // Scénario 3 : INSA Rangueil to R2
    // mode ALL_DISTANCE,
    // Comparaison avec Bellman-Ford .
     
    @Test
    public void testInsaRangueilToR2_Distance() throws Exception {
        testScenario(new TestScenario(
            MAP_DIR  + "insa.mapgr",
            PATH_DIR + "path_fr31insa_rangueil_r2.path",
            FILTER_ALL_DISTANCE,
            552, 526,
            true  // compare avec Bellman-Ford
        ));
    }


    // trajet moyen en distance 
    // Scénario 4: INSA to Bikini,
    // mode CAR_Distance.
    // Ne doit pas passer par le canal.
     
    @Test
    public void testInsaToBikini_DistanceCar() throws Exception {
        testScenario(new TestScenario(
            MAP_DIR + "toulouse.mapgr",
            FILTER_CAR_DISTANCE,
            14531, 5910
        ));
    }


  
    // Scénario 5 : INSA to Bikini
    // mode TEMPS piéton
    // chemin différent du scénario 4 car optimisé en temps et non en distance
    // peut passer par le canal
     
    @Test
    public void testInsaToBikini_TimePedestrian() throws Exception {
        testScenario(new TestScenario(
            MAP_DIR + "toulouse.mapgr",
            FILTER_PEDESTRIAN_TIME,
            14531, 5910
        ));
    }
    
    // trajet long
    // Scénario 6: Paris to Marseille en voiture
    public void TestParisToMarseille_CarDistance() throws Exception{
        testScenario(new TestScenario(MAP_DIR+"france.mapgr",
                                     FILTER_CAR_DISTANCE, 
                                     6682670 ,988889
                                    )); 

    } 
    
    /**
     * Scénario 7 : tester l'inegalié triangulaire sur différentes cartes avec différents filtres
     */

    @Test
    public void testTriangulaireInsa_Distance() throws Exception {
        Graph graph = loadGraph(MAP_DIR + "insa.mapgr");
        testInegaliteTriangulaire(graph, 552, 305, 526, FILTER_ALL_DISTANCE);
    }

    @Test
    public void testTriangulaireToulouse_Distance() throws Exception {
        Graph graph = loadGraph(MAP_DIR + "toulouse.mapgr");
        testInegaliteTriangulaire(graph, 14531, 1000, 5910, FILTER_CAR_DISTANCE);
    }

    @Test
    public void testTriangulaireToulouse_Temps() throws Exception {
        Graph graph = loadGraph(MAP_DIR + "toulouse.mapgr");
        testInegaliteTriangulaire(graph, 14531, 1000, 5910, FILTER_PEDESTRIAN_TIME);
    } 

    /**
     * Scénario 8 : Dijkstra et A* doivent avoir le même coût 
     */

    @Test
    public void testNoeudsInsa_Distance() throws Exception {
        Graph graph = loadGraph(MAP_DIR + "insa.mapgr");
        testNombreNoeudsExplores(graph, 552, 526, FILTER_ALL_DISTANCE);
    }

    @Test
    public void testNoeudsToulouse_Distance() throws Exception {
        // Sur grande carte, le gain de A* doit etre significatif
        Graph graph = loadGraph(MAP_DIR + "toulouse.mapgr");
        testNombreNoeudsExplores(graph, 14531, 5910, FILTER_CAR_DISTANCE);
    }

    @Test
    public void testNoeudsToulouse_Temps() throws Exception {
        Graph graph = loadGraph(MAP_DIR + "toulouse.mapgr");
        testNombreNoeudsExplores(graph, 14531, 5910, FILTER_PEDESTRIAN_TIME);
    }


    /**
     * Scénario 9:tout sous-chemin d'un plus court chemin est lui-même un plus court chemin. 
     * Je prends un noeud B qui se trouve sur le chemin optimal A-C, 
     * et je vérifie que le coût A-B plus le coût B-C est exactement égal au coût A-C.
     */

    @Test
    public void testPrincipeOptimaliteInsa_Distance() throws Exception {
        Graph graph = loadGraph(MAP_DIR + "insa.mapgr");

        // On trouve d'abord le chemin complet pour extraire etre sur qu'on extrait un point qui appartient a ce chemin optimal
        ShortestPathData dataAC = new ShortestPathData(graph, graph.get(552), graph.get(526),ArcInspectorFactory.getAllFilters().get(FILTER_ALL_DISTANCE));
        ShortestPathSolution solAC = new DijkstraAlgorithm(dataAC).run();
        assumeTrue(solAC.getStatus() == Status.OPTIMAL);

        // le neorud B est le milieu du chemin actuel
        List<Arc> arcs = solAC.getPath().getArcs();
        int idB = arcs.get(arcs.size() / 2).getOrigin().getId();

        testPrincipeOptimalite(graph, 552, idB, 526, FILTER_ALL_DISTANCE);
    }


    @Test
    public void testPrincipeOptimaliteToulouse_Distance() throws Exception {
        Graph graph = loadGraph(MAP_DIR + "toulouse.mapgr");

        ShortestPathData dataAC = new ShortestPathData(
            graph, graph.get(14531), graph.get(5910),
            ArcInspectorFactory.getAllFilters().get(FILTER_CAR_DISTANCE)
        );
        ShortestPathSolution solAC = new DijkstraAlgorithm(dataAC).run();
        assumeTrue(solAC.getStatus() == Status.OPTIMAL);

        List<Arc> arcs = solAC.getPath().getArcs();
        int idB = arcs.get(arcs.size() / 2).getOrigin().getId();

        testPrincipeOptimalite(graph, 14531, idB, 5910, FILTER_CAR_DISTANCE);
    }

    @Test
    public void testPrincipeOptimaliteInsa_AvecAStar() throws Exception {
        Graph graph = loadGraph(MAP_DIR + "insa.mapgr");

        ShortestPathData dataAC = new ShortestPathData(
            graph, graph.get(552), graph.get(526),
            ArcInspectorFactory.getAllFilters().get(FILTER_ALL_DISTANCE)
        );
        ShortestPathSolution solAC = new AStarAlgorithm(dataAC).run();
        assumeTrue(solAC.getStatus() == Status.OPTIMAL);

        List<Arc> arcs = solAC.getPath().getArcs();
        int idB = arcs.get(arcs.size() / 2).getOrigin().getId();

        testPrincipeOptimalite(graph, 552, idB, 526, FILTER_ALL_DISTANCE);
    }
    



/***********************************************TESTS ALEATOIRES*************************************************************************************/


    /**
    * En exécutant les tests plusieurs fois, j'ai remarqué que les résultats
    * changeaient à chaque fois . Normal, les IDs de noeuds sont tirés aléatoirement
    * donc les scénarios testés ne sont jamais les mêmes.

    * j'utilise ainsi une seed fixe pour initialiser
    * le générateur aléatoire. Ainsi, la même séquence de noeuds est tirée à chaque
    * exécution.
    */
    private void testScenariosAleatoires(String mapFile, int filterIndex,int nbScenarios, long seed ) throws Exception {
    Graph graph = loadGraph(mapFile);
    Random random = new Random(seed);
    int nbNoeuds = graph.size();
    boolean petitGraphe = mapFile.contains("insa");

    int nbReussis  = 0;
    int nbSkippes  = 0;
    int nbEchecs   = 0;
  
    

    for (int i = 0; i < nbScenarios; i++) {

        int idOrigin = random.nextInt(nbNoeuds); // génére un nombre aléatoire entre 0 et nbNoeuds
        int idDest   = random.nextInt(nbNoeuds);

        try{

            ShortestPathData data = new ShortestPathData(graph, graph.get(idOrigin), graph.get(idDest),ArcInspectorFactory.getAllFilters().get(filterIndex));

            DijkstraAlgorithm dijkstra = new DijkstraAlgorithm(data);
            AStarAlgorithm    aStar    = new AStarAlgorithm(data);

            ShortestPathSolution solDijkstra = dijkstra.run();
            ShortestPathSolution solAStar    = aStar.run();

            
            // Test : même statut
            assertEquals("Statuts différents pour " + idOrigin + "-" + idDest, solDijkstra.getStatus(), solAStar.getStatus());
            

            if (solDijkstra.getStatus() == Status.INFEASIBLE) continue;

            // Test: même coût
            double coutDisjkstra = computeCost(solDijkstra.getPath(), filterIndex);
            double coutAstar = computeCost(solDijkstra.getPath(), filterIndex);

            assertEquals("Coût Disjkstra != Coût A* pour "+ idOrigin+ " - "+idDest, coutDisjkstra,coutAstar,COST_DELTA);

            // Test : chemin valide
            assertTrue("Dijksra path pas valide", solDijkstra.getPath().isValid());
            assertTrue("A* path pas valide", solAStar.getPath().isValid());
            
            if (petitGraphe==false) {
                
                // Test : principe optimalité
                List <Arc> arcs = solDijkstra.getPath().getArcs();
                if (arcs.size()>=2) {
                    int idB = arcs.get(arcs.size()/2).getOrigin().getId();
                    testPrincipeOptimalite(graph, idOrigin, idB, idDest, filterIndex);
                }

                //Test : inégalité triangulaire
                int idIntermediaire = random.nextInt(nbNoeuds);
                testInegaliteTriangulaire(graph, idOrigin, idIntermediaire, idDest, filterIndex);

            } else {  // petit graphe, on compare avec bellman ford
                ShortestPathSolution solBellman = new BellmanFordAlgorithm(data).run();
                assertEquals("statut Bellman != statut Dijsktra pour "+ idOrigin+ " - " +idDest, solBellman.getStatus(), solDijkstra.getStatus());
                if (solBellman.getStatus()== Status.OPTIMAL);
                    double coutBellman = computeCost(solBellman.getPath(), filterIndex);
                    assertEquals("cout Bellman != cout Dijsktra pour "+ idOrigin+ " - " +idDest, coutBellman, coutDisjkstra, COST_DELTA);
            }
            nbReussis++;
        } catch (ScenarioInapplicableException e) {
        // scénario inapplicable donc je skippe
        System.out.println("Scénario " + i + " skippé : " + e.getMessage());
        nbSkippes++;

        } catch (AssertionError e) {
        // vrai échec ca veut dire que l'algo a obtenu un mauvais résultat
        System.out.println("ECHEC du Scénario " + i + " (" + idOrigin + "-" + idDest + ") : " + e.getMessage());
        nbEchecs++;
        }

    }

    System.out.println("Résultats pour " + mapFile );
    System.out.println("Réussis  : " + nbReussis);
    System.out.println("Skippés  : " + nbSkippes);
    System.out.println("Échoués  : " + nbEchecs);


    // je veux 0 échecs sinon tout le test échoue et passe en rouge
    // j'utilise assertEquals pour faire échouer le test 
    assertEquals("Des scénarios ont échoué", 0, nbEchecs);
    
}

    

    // on teste sur la carte de l'insa , petite carte donc on se permet un nbScenarios grand
    @Test
    public void testAleatoireInsa_Distance() throws Exception {
        testScenariosAleatoires(MAP_DIR + "insa.mapgr",FILTER_ALL_DISTANCE,100, 123);
    }

    @Test
    public void testAleatoireInsa_Temps() throws Exception {
        testScenariosAleatoires(MAP_DIR + "insa.mapgr",FILTER_ALL_TIME,100, 123);
    }
    
    @Test
    public void testAleatoireInsa_DistanceVoiture() throws Exception {
        testScenariosAleatoires(MAP_DIR + "insa.mapgr",FILTER_CAR_DISTANCE,100, 123);
    }

    // on teste sur la carte de Toulouse, moins de nbScenarios
    @Test
    public void testAleatoireToulouse_Distance() throws Exception {
        testScenariosAleatoires(MAP_DIR+"toulouse.mapgr", FILTER_ALL_DISTANCE, 20, 123);
    }

    @Test
    public void testAleatoireToulouse_Temps() throws Exception {
        testScenariosAleatoires(MAP_DIR+"toulouse.mapgr", FILTER_ALL_TIME, 20, 123);
    }

    @Test
     public void testAleatoireToulouse_DistanceVoiture() throws Exception {
        testScenariosAleatoires(MAP_DIR+"toulouse.mapgr", FILTER_CAR_DISTANCE, 20, 123);
    }

    //on teste sur une très grande carte , ex: Paris
    @Test
    public void testAleatoireParis_Distance() throws Exception {
        testScenariosAleatoires(MAP_DIR+"paris.mapgr", FILTER_ALL_DISTANCE, 5, 123);
    }

    @Test 
    public void testAleatoireParis_Temps() throws Exception {
        testScenariosAleatoires(MAP_DIR+"paris.mapgr", FILTER_ALL_TIME, 5, 123);
    }
    
    








}
