# Networked Checkers Game

A full-featured multiplayer checkers application built with Java featuring a client-server architecture, real-time matchmaking, and persistent player statistics.

## Overview

This project demonstrates core networking and distributed systems principles by implementing a complete checkers game platform where multiple clients can connect to a central server, log in, queue for matches, and play synchronized games. The application includes both command-line and graphical user interfaces for the client, with a server management interface for monitoring active games and players.

## Features

- **User Authentication & Management**: Secure login system with unique username validation (3-16 alphanumeric characters and underscores)
- **Player Challenges**: Players can choose who they play against or choose to enter a queue
- **Automatic Matchmaking**: Queue-based system that automatically pairs waiting players for matches
- **Real-time Game Synchronization**: Live board state updates between players with move validation
- **Game Statistics Tracking**: Per-user head-to-head records against opponents (wins, losses, streaks)
- **In-Game Chat**: Players can communicate during active matches
- **Rematch Voting**: Option to replay against the same opponent
- **Graphical Interfaces**: JavaFX-based GUI for both client and server with user-friendly controls
- **Standard Checkers Rules**: Complete implementation including:
  - Piece promotion to kings
  - Forced captures
  - Win conditions (opponent pieces eliminated or no legal moves)
  - Draw by 40-move non-capture rule (80 ply)

## Architecture

### Technology Stack
- **Language**: Java 11
- **Build Tool**: Maven
- **GUI Framework**: JavaFX 19.0.2.1
- **Testing**: JUnit 5
- **Networking**: Java Sockets with Object Serialization

### Project Structure
```
P3Server/          - Server application handling game logic and player management
├── src/main/java/
│   ├── Server.java         - Core server logic and matchmaking
│   ├── GuiServer.java      - Server management interface
│   └── Message.java        - Serializable message protocol
└── pom.xml

P3Client/          - Client application for players
├── src/main/java/
│   ├── Client.java         - Network communication layer
│   ├── GuiClient.java      - Player interface
│   └── Message.java        - Shared protocol definition
└── pom.xml
```

### Communication Protocol
The client and server communicate via a custom serializable `Message` protocol supporting:
- `LOGIN_REQUEST` / `LOGIN_RESPONSE`: Authentication
- `JOIN_QUEUE`: Matchmaking registration
- `MATCH_FOUND`: Game initialization
- `GAME_STATE`: Board synchronization
- `MOVE`: Player moves with validation
- `CHAT`: In-game messaging
- `REMATCH_REQUEST` / `REMATCH_RESPONSE`: Post-game replay
- `SERVER_STATE`: Statistics and player lists
- `SYSTEM`: Status notifications

## Getting Started

### Prerequisites
- Java 11 or higher
- Maven 3.6+
- Display server (for GUI components)

### Setup & Build

1. **Clone/navigate to the project directory**
```bash
cd Project3
```

2. **Build both modules**
```bash
# Build server
cd P3Server
mvn clean package

# Build client  
cd ../P3Client
mvn clean package
```

3. **Run the Server**
```bash
cd P3Server
mvn exec:java@server
# Or run the JAR directly
java -cp target/classes:target/dependency/* GuiServer
```

4. **Run the Client (GUI)**
```bash
cd P3Client
mvn exec:java@client
# Or run the JAR directly
java -cp target/classes:target/dependency/* GuiClient
```

The client will automatically attempt to connect to `localhost:5555`. Multiple clients can be launched simultaneously for multiplayer gameplay.

### Default Connection Settings
- **Server Host**: 127.0.0.1 (localhost)
- **Server Port**: 5555

## Gameplay Instructions

1. **Login**: Enter a valid 3-16 character username when prompted
2. **Find a Match**: Click "Join Queue" to enter the matchmaking pool or click on a player and challenge them
3. **Play**: Once matched, make moves by selecting a piece and valid destination
4. **Chat**: Send messages to your opponent during the match
5. **Rematch**: After the game ends, vote to play again or return to the queue

## Key Implementation Details

- **Thread-Safe Operations**: Server uses synchronized collections for managing concurrent clients
- **Non-Blocking I/O**: Client reader thread handles incoming messages while UI remains responsive
- **Game State Validation**: Move legality enforced server-side to prevent cheating
- **Graceful Disconnection**: Automatic cleanup and opponent notification on connection loss
- **8x8 Board Encoding**: Dark squares indexed [0-7][0-7] with piece values:
  - RED: 1 (man), 2 (king)
  - BLACK: -1 (man), -2 (king)
  - Empty: 0

## Learning Outcomes

This project demonstrates proficiency in:
- **Distributed Systems**: Multi-client server architecture with concurrent session management
- **Network Programming**: Socket-based communication and custom serialization protocols
- **Object-Oriented Design**: Separation of concerns between client/server, UI/logic, and networking layers
- **Concurrent Programming**: Thread-safe collections, synchronization, and event handling
- **GUI Development**: JavaFX for responsive user interfaces

## Future Enhancements

- Persistent player database (SQL backend)
- Elo rating system for competitive ranking
- Game replay functionality
- Web-based client (using JavaFX WebView or transitioning to web framework)
- Advanced AI opponent for single-player mode
- Spectator mode for watching live matches
- Configurable server settings (port, board size, time controls)

## Author

Built as a course project for CS 342 (Software Design) at University of Illinois Chicago, demonstrating practical applications of software design principles in a real-time networked game environment.

---

**Note**: This is an educational project created for UIC CS 342. For questions or suggestions, please contact the author.
