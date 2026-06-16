import java.util.Scanner;

public class Main {
    public static void main(String[] args) throws Exception {
        System.out.print("$ ");
        Scanner sc = new Scanner(System.in);
        String command = sc.nextLine();
        if(command.startsWith("echo ")){
            System.out.println(command + "\n");
        }
        while (true) { 
        System.out.print("$ ");
        String command2 = sc.nextLine();
        if(command2.startsWith("echo ")){
            System.out.println(command2 + "\n");
        }
        }
    }
}
