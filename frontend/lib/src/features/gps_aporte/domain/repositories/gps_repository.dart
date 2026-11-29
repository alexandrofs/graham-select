import '../entities/gps_simulation.dart';

abstract class GpsRepository {
  /// Simula o aporte (stateless; nada é persistido). Lança
  /// [GpsSimulationException] em caso de falha.
  Future<GpsSimulation> simulate(double amount);
}
