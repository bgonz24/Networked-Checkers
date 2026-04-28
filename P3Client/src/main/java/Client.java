import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.util.function.Consumer;

public class Client extends Thread {

	private Socket sock;
	private ObjectInputStream in;
	private ObjectOutputStream out;
	private final Consumer<Message> onMessage;
	private volatile boolean connected;

	Client(Consumer<Message> callback) {
		this.onMessage = callback;
		this.connected = false;
	}

	@Override
	public void run() {
		connectToServer();
		if (!connected) {
			return;
		}

		readMessagesForever();
	}

	private void connectToServer() {
		try {
			sock = new Socket("127.0.0.1", 5555);
			sock.setTcpNoDelay(true);
			out = new ObjectOutputStream(sock.getOutputStream());
			out.flush();
			in = new ObjectInputStream(sock.getInputStream());
			connected = true;
			onMessage.accept(Message.system("Connected to server."));
		} catch (Exception e) {
			onMessage.accept(Message.system("Unable to connect to server."));
			connected = false;
		}
	}

	private void readMessagesForever() {
		while (connected) {
			try {
				Object raw = in.readObject();
				if (raw instanceof Message) {
					Message msg = (Message) raw;
					onMessage.accept(msg);
				}
			} catch (Exception e) {
				connected = false;
				onMessage.accept(Message.system("Disconnected from server."));
				closeConnection();
			}
		}
	}

	public boolean isConnectedToServer() {
		return connected;
	}

	public void sendLogin(String username) {
		sendMessage(Message.loginRequest(username));
	}

	public void sendMove(String username, String matchId, int fromRow, int fromCol, int toRow, int toCol) {
		sendMessage(Message.move(username, matchId, fromRow, fromCol, toRow, toCol));
	}

	public void sendJoinQueue(String username) {
		sendMessage(Message.joinQueue(username));
	}

	public void sendChallengeRequest(String username, String opponent) {
		sendMessage(Message.challengeRequest(username, opponent));
	}

	public void sendChallengeResponse(String username, String challenger, boolean accepted) {
		sendMessage(Message.challengeResponse(username, challenger, accepted, ""));
	}

	public void sendMatchChat(String username, String opponent, String matchId, String text) {
		sendMessage(Message.chat(username, opponent, matchId, text));
	}

	public void sendRematchRequest(String username, String matchId) {
		sendMessage(Message.rematchRequest(username, matchId));
	}

	public void sendRematchDecline(String username, String matchId) {
		sendMessage(Message.rematchDecline(username, matchId));
	}

	private synchronized void sendMessage(Message message) {
		if (!connected || out == null || message == null) {
			return;
		}
		try {
			out.writeObject(message);
			out.flush();
		} catch (IOException e) {
			connected = false;
			onMessage.accept(Message.system("Failed to send message."));
		}
	}

	public void closeConnection() {
		connected = false;
		try {
			if (in != null) {
				in.close();
			}
		} catch (IOException e) {
			// Ignore close error.
		}

		try {
			if (out != null) {
				out.close();
			}
		} catch (IOException e) {
			// Ignore close error.
		}

		try {
			if (sock != null) {
				sock.close();
			}
		} catch (IOException e) {
			// Ignore close error.
		}
	}
}
